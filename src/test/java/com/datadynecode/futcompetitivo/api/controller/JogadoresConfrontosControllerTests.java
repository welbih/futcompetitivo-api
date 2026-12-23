package com.datadynecode.futcompetitivo.api.controller;

import com.datadynecode.futcompetitivo.api.suporte.HistoricoJogadorFixture;
import com.jayway.jsonpath.JsonPath;
import jakarta.persistence.EntityManager;
import java.net.URI;
import java.net.http.*;
import java.util.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.env.Environment;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(webEnvironment=SpringBootTest.WebEnvironment.RANDOM_PORT,properties={
        "spring.datasource.url=jdbc:h2:mem:confrontos-http;DB_CLOSE_DELAY=-1",
        "spring.jpa.show-sql=false","spring.jpa.open-in-view=false"})
@ActiveProfiles("test")
class JogadoresConfrontosControllerTests {
    @Autowired EntityManager em;
    @Autowired PlatformTransactionManager transactions;
    @Autowired Environment environment;
    Long jogadorId,adversarioId;
    List<Long> campeonatos,x1;

    @BeforeEach
    void preparar() {
        new TransactionTemplate(transactions).executeWithoutResult(status -> {
            var f=new HistoricoJogadorFixture(em); jogadorId=f.jogador.getId(); adversarioId=f.rivalUm.getId();
            campeonatos=List.of(f.campeonato(f.dois,true,3,1).getId(),f.campeonato(f.dois,false,0,2).getId(),f.campeonato(f.dois,true,1,1).getId());
            x1=List.of(f.x1(f.dois,true,4,0).getId(),f.x1(f.dois,false,2,2).getId(),f.x1(f.dois,true,0,1).getId());
            f.campeonato(f.tres,true,99,0); f.x1(f.tres,false,99,0);
        });
    }

    @Test
    void publicoSemResumoGeralRetornaContratoCompleto() throws Exception {
        var response=get(jogadorId,adversarioId,"");
        assertEquals(200,response.statusCode(),response.body());
        assertTrue(response.headers().firstValue("Content-Type").orElseThrow().contains("application/json"));
        Map<String,Object> raiz=JsonPath.read(response.body(),"$");
        assertEquals(Set.of("jogador","adversario","campeonatos","x1"),raiz.keySet());
        Map<String,Object> identificacao=JsonPath.read(response.body(),"$.jogador");
        assertEquals(Set.of("id","nome","apelido"),identificacao.keySet());
        assertEquals("Ana",identificacao.get("nome")); assertEquals("A10",identificacao.get("apelido"));
        assertEquals(Map.of("totalPartidas",3,"vitoriasJogador",1,"vitoriasAdversario",1,"empates",1,"golsJogador",4,"golsAdversario",4),
                JsonPath.read(response.body(),"$.campeonatos.resumo"));
        assertEquals(Map.of("totalPartidas",3,"vitoriasJogador",1,"vitoriasAdversario",1,"empates",1,"golsJogador",6,"golsAdversario",3),
                JsonPath.read(response.body(),"$.x1.resumo"));
        for(String origem:List.of("campeonatos","x1")) {
            Map<String,Object> historico=JsonPath.read(response.body(),"$."+origem+".historico");
            assertEquals(Set.of("content","page","size","totalElements","totalPages"),historico.keySet());
            assertEquals(0,historico.get("page")); assertEquals(20,historico.get("size"));
            assertEquals(3,historico.get("totalElements")); assertEquals(1,historico.get("totalPages"));
        }
        Map<String,Object> partida=JsonPath.read(response.body(),"$.campeonatos.historico.content[0]");
        assertEquals(Set.of("partidaId","origem","jogador","adversario","jogadorMandante","equipeJogador","equipeAdversario", "golsJogador","golsAdversario",
                "penaltis","competicao","fase","rodada","idaOuVolta","numeroPartida","dataPartida"),partida.keySet());
        assertEquals("CAMPEONATO",partida.get("origem")); assertNull(partida.get("dataPartida"));
        assertEquals("https://example.com/azul.png",JsonPath.read(response.body(),"$.campeonatos.historico.content[0].equipeJogador.logoUrl"));
        assertEquals("Bruno",JsonPath.read(response.body(),"$.campeonatos.historico.content[0].adversario.nome"));
        assertEquals("B9",JsonPath.read(response.body(),"$.campeonatos.historico.content[0].adversario.apelido"));
        assertEquals("Liga da Vila",JsonPath.read(response.body(),"$.campeonatos.historico.content[0].competicao.organizacao.nome"));
        assertEquals("X1",JsonPath.read(response.body(),"$.x1.historico.content[0].origem"));
        assertNull(JsonPath.read(response.body(),"$.x1.historico.content[0].fase"));
        assertEquals(1,(int)JsonPath.read(response.body(),"$.x1.historico.content[0].numeroPartida"));
    }

    @Test
    void paginacaoIndependenteNaoLimitaResumos() throws Exception {
        var response=get(jogadorId,adversarioId,"?paginaCampeonatos=1&tamanhoCampeonatos=1&paginaX1=0&tamanhoX1=2");
        assertEquals(200,response.statusCode(),response.body());
        assertEquals(campeonatos.get(1).longValue(),((Number)JsonPath.read(response.body(),"$.campeonatos.historico.content[0].partidaId")).longValue());
        List<Number> pessoal=JsonPath.read(response.body(),"$.x1.historico.content[*].partidaId");
        assertEquals(List.of(x1.get(2),x1.get(1)),pessoal.stream().map(Number::longValue).toList());
        assertEquals(3,(int)JsonPath.read(response.body(),"$.campeonatos.resumo.totalPartidas"));
        assertEquals(3,(int)JsonPath.read(response.body(),"$.x1.resumo.totalPartidas"));
        assertEquals(1,(int)JsonPath.read(response.body(),"$.campeonatos.historico.page"));
        assertEquals(3,(int)JsonPath.read(response.body(),"$.campeonatos.historico.totalPages"));
        assertEquals(0,(int)JsonPath.read(response.body(),"$.x1.historico.page"));
        assertEquals(2,(int)JsonPath.read(response.body(),"$.x1.historico.totalPages"));
        var fora=get(jogadorId,adversarioId,"?paginaCampeonatos=2147483647&paginaX1=100");
        assertEquals(200,fora.statusCode(),fora.body());
        assertEquals(List.of(),JsonPath.read(fora.body(),"$.campeonatos.historico.content"));
        assertEquals(List.of(),JsonPath.read(fora.body(),"$.x1.historico.content"));
        assertEquals(3,(int)JsonPath.read(fora.body(),"$.campeonatos.historico.totalElements"));
    }

    @Test
    void validaParametrosEIdsComProblemDetail() throws Exception {
        var igual=get(jogadorId,jogadorId,""); assertEquals(400,igual.statusCode());
        assertTrue(igual.headers().firstValue("Content-Type").orElseThrow().contains("application/problem+json"));
        assertEquals(404,get(Long.MAX_VALUE,adversarioId,"").statusCode());
        var ausente=get(jogadorId,Long.MAX_VALUE,""); assertEquals(404,ausente.statusCode());
        assertEquals("Jogador nao encontrado: "+Long.MAX_VALUE,JsonPath.read(ausente.body(),"$.detail"));
        assertEquals(400,get(-1L,adversarioId,"").statusCode());
        for(String parametro:List.of("paginaCampeonatos=-1","tamanhoCampeonatos=0","tamanhoCampeonatos=101",
                "paginaX1=-1","tamanhoX1=0","tamanhoX1=101","paginaX1=1.5","tamanhoCampeonatos=abc","paginaCampeonatos=2147483648")) {
            var resposta=get(jogadorId,adversarioId,"?"+parametro);
            assertEquals(400,resposta.statusCode(),parametro+": "+resposta.body());
        }
        assertEquals(200,get(jogadorId,adversarioId,"?tamanhoCampeonatos=100&tamanhoX1=100").statusCode());
    }

    @Test
    void permiteInativosEModalidadeSemHistorico() throws Exception {
        var ids=new TransactionTemplate(transactions).execute(status -> {
            var f=new HistoricoJogadorFixture(em); f.jogador.setAtivo(false); f.rivalUm.setAtivo(false);
            f.campeonato(f.dois,false,2,1); return List.of(f.jogador.getId(),f.rivalUm.getId());
        });
        var response=get(ids.getFirst(),ids.getLast(),""); assertEquals(200,response.statusCode(),response.body());
        assertEquals(1,(int)JsonPath.read(response.body(),"$.campeonatos.resumo.vitoriasJogador"));
        assertEquals(Map.of("totalPartidas",0,"vitoriasJogador",0,"vitoriasAdversario",0,"empates",0,"golsJogador",0,"golsAdversario",0),
                JsonPath.read(response.body(),"$.x1.resumo"));
        assertEquals(List.of(),JsonPath.read(response.body(),"$.x1.historico.content"));
        assertEquals(0,(int)JsonPath.read(response.body(),"$.x1.historico.totalPages"));
    }

    private HttpResponse<String> get(Long jogador,Long adversario,String query) throws Exception {
        var request=HttpRequest.newBuilder(URI.create("http://localhost:"+environment.getProperty("local.server.port")
                +"/jogadores/"+jogador+"/confrontos/"+adversario+query)).GET().build();
        try(var client=HttpClient.newHttpClient()) {return client.send(request,HttpResponse.BodyHandlers.ofString());}
    }
}
