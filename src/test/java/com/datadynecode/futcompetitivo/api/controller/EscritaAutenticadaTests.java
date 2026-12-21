package com.datadynecode.futcompetitivo.api.controller;

import com.datadynecode.futcompetitivo.api.dto.UsuarioRequest;
import com.datadynecode.futcompetitivo.api.service.UsuarioService;
import com.jayway.jsonpath.JsonPath;
import java.net.*;
import java.net.http.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.stream.Stream;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.env.Environment;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;
import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(webEnvironment=SpringBootTest.WebEnvironment.RANDOM_PORT,properties={
        "spring.datasource.url=jdbc:h2:mem:escrita-autenticada;DB_CLOSE_DELAY=-1",
        "spring.jpa.show-sql=false","security.client-id=escrita-teste","security.client-secret=segredo-teste"})
@ActiveProfiles("test")
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class EscritaAutenticadaTests {
    @Autowired Environment environment;
    @Autowired UsuarioService usuarios;
    @Autowired @Qualifier("requestMappingHandlerMapping") RequestMappingHandlerMapping mappings;
    private final HttpClient client=HttpClient.newHttpClient();
    private String token;

    @BeforeAll
    void autenticarFixture() throws Exception {
        usuarios.cadastrar(new UsuarioRequest("Escritor","Teste","escritor@example.com","Usuario123!"));
        String basic=Base64.getEncoder().encodeToString("escrita-teste:segredo-teste".getBytes(StandardCharsets.UTF_8));
        var login=enviar("POST","/oauth2/token",
                "grant_type=urn:futcompetitivo:params:oauth:grant-type:password&username=escritor%40example.com&password=Usuario123%21",
                "Basic "+basic,"application/x-www-form-urlencoded");
        assertEquals(200,login.statusCode(),login.body());
        token="Bearer "+JsonPath.read(login.body(),"$.access_token");
    }

    @AfterAll void fecharCliente() {client.close();}

    @TestFactory
    Stream<DynamicTest> todasAsRotasDeEscritaRejeitamAnonimosETokensInvalidos() {
        Set<String> rotas=new TreeSet<>();
        mappings.getHandlerMethods().forEach((mapping,handler) -> {
            if(!handler.getBeanType().getPackageName().equals("com.datadynecode.futcompetitivo.api.controller")) return;
            for(var metodo:mapping.getMethodsCondition().getMethods()) {
                if(!Set.of("POST","PUT","PATCH","DELETE").contains(metodo.name())) continue;
                for(String path:mapping.getPatternValues()) rotas.add(metodo.name()+" "+path);
            }
        });
        assertTrue(rotas.size()>=30,"O teste deve cobrir os controllers reais da API");
        return rotas.stream().flatMap(rota -> Stream.of("anonimo","token-invalido").map(cenario ->
                DynamicTest.dynamicTest(rota+" / "+cenario,() -> {
                    int separador=rota.indexOf(' ');
                    String metodo=rota.substring(0,separador);
                    String path=rota.substring(separador+1).replaceAll("\\{[^}]+}","9223372036854775807");
                    var response=enviar(metodo,path,"{}",cenario.equals("anonimo") ? null:"Bearer invalido","application/json");
                    assertEquals(401,response.statusCode(),response.body());
                })));
    }

    @Test
    void regraPadraoProtegeAteRotasNaoMapeadas() throws Exception {
        for(String metodo:List.of("POST","PUT","PATCH","DELETE"))
            assertEquals(401,enviar(metodo,"/escrita-futura",null,null,null).statusCode());
    }

    @Test
    void consultasPublicasContinuamSemSessaoEPreflightAceitaEscritaAutenticada() throws Exception {
        for(String path:List.of("/jogadores","/equipes","/organizacoes","/participantes","/campeonatos","/x1","/usuarios","/actuator/health")) {
            assertEquals(200,enviar("GET",path,null,null,null).statusCode(),path);
            assertEquals(200,enviar("HEAD",path,null,null,null).statusCode(),path);
        }
        var request=HttpRequest.newBuilder(uri("/campeonatos"))
                .header("Origin","http://localhost:4200").header("Access-Control-Request-Method","POST")
                .header("Access-Control-Request-Headers","authorization,content-type")
                .method("OPTIONS",HttpRequest.BodyPublishers.noBody()).build();
        var preflight=client.send(request,HttpResponse.BodyHandlers.ofString());
        assertEquals(200,preflight.statusCode());
        assertEquals("http://localhost:4200",preflight.headers().firstValue("Access-Control-Allow-Origin").orElseThrow());
    }

    @Test
    void usuarioComumPodeCadastrarEEditarRecursosSemGanharPermissaoAdmin() throws Exception {
        var jogador=enviar("POST","/jogadores","{\"nome\":\"Criado com sessao\"}",token,"application/json");
        assertEquals(201,jogador.statusCode(),jogador.body());
        Number jogadorId=JsonPath.read(jogador.body(),"$.id");
        assertEquals(200,enviar("PUT","/jogadores/"+jogadorId,"{\"nome\":\"Editado com sessao\"}",token,"application/json").statusCode());
        var equipe=enviar("POST","/equipes","{\"nome\":\"Equipe com sessao\",\"logoUrl\":\"https://example.com/logo.png\"}",token,"application/json");
        assertEquals(201,equipe.statusCode(),equipe.body());
        Number equipeId=JsonPath.read(equipe.body(),"$.id");
        String selecao="{\"jogadorId\":"+jogadorId+",\"equipeId\":"+equipeId+"}";
        var participante=enviar("POST","/participantes",selecao,token,"application/json");
        assertEquals(201,participante.statusCode(),participante.body());
        Number participanteId=JsonPath.read(participante.body(),"$.id");
        assertEquals(200,enviar("PUT","/participantes/"+participanteId,selecao,token,"application/json").statusCode());
        for(String path:List.of("/jogadores/"+jogadorId,"/equipes/"+equipeId,"/campeonatos/9223372036854775807",
                "/campeonatos/9223372036854775807/participantes/1/desistencia"))
            assertEquals(403,enviar("DELETE",path,null,token,null).statusCode());
        assertEquals(403,enviar("GET","/campeonatos/9223372036854775807/mata-mata/vagas",null,token,null).statusCode());
        assertEquals(403,enviar("HEAD","/campeonatos/9223372036854775807/mata-mata/vagas",null,token,null).statusCode());
    }

    @Test
    void usuarioComumRegistraResultadosEBatchEFinalizaRodadas() throws Exception {
        var org=enviar("POST","/organizacoes","{\"nome\":\"Liga autenticada\",\"ativo\":true}",token,"application/json");
        assertEquals(201,org.statusCode(),org.body());
        Number orgId=JsonPath.read(org.body(),"$.id");
        String cadastro="{\"organizacaoId\":"+orgId+",\"edicao\":1,\"participantes\":[{\"jogadorId\":1,\"equipeId\":1},"
                +"{\"jogadorId\":2,\"equipeId\":2},{\"jogadorId\":3,\"equipeId\":3},{\"jogadorId\":4,\"equipeId\":4}]}";
        var criado=enviar("POST","/campeonatos",cadastro,token,"application/json");
        assertEquals(201,criado.statusCode(),criado.body());
        Number id=JsonPath.read(criado.body(),"$.id"); String base="/campeonatos/"+id;
        assertEquals(200,enviar("PUT",base,cadastro,token,"application/json").statusCode());
        var iniciado=enviar("POST",base+"/iniciar","{\"formato\":\"LIGA\"}",token,"application/json");
        assertEquals(200,iniciado.statusCode(),iniciado.body());
        java.util.List<Number> jogos=JsonPath.read(iniciado.body(),"$.fases[0].rodadas[0].partidas[*].id");
        Number rodada=JsonPath.read(iniciado.body(),"$.fases[0].rodadas[0].id");
        String placar="{\"golsMandante\":2,\"golsVisitante\":1}";
        assertEquals(401,enviar("PUT",base+"/partidas/"+jogos.getFirst()+"/resultado",placar,null,"application/json").statusCode());
        assertEquals(200,enviar("PUT",base+"/partidas/"+jogos.getFirst()+"/resultado",placar,token,"application/json").statusCode());
        String lote="{\"resultados\":[{\"partidaId\":"+jogos.getLast()+",\"resultado\":"+placar+"}]}";
        var batch=enviar("PUT",base+"/rodadas/"+rodada+"/resultados",lote,token,"application/json");
        assertEquals(200,batch.statusCode(),batch.body());
        assertEquals(200,enviar("POST",base+"/rodadas/"+rodada+"/finalizar",null,token,null).statusCode());
    }

    @Test
    void cadastroEAtivacaoDeUsuariosExigemSessaoETrocaDeSenhaMantemTitular() throws Exception {
        String cadastro="{\"nome\":\"Novo\",\"sobrenome\":\"Teste\",\"email\":\"novo-escrita@example.com\",\"senha\":\"Usuario123!\"}";
        assertEquals(401,enviar("POST","/usuarios",cadastro,null,"application/json").statusCode());
        var criado=enviar("POST","/usuarios",cadastro,token,"application/json");
        assertEquals(201,criado.statusCode(),criado.body());
        Number id=JsonPath.read(criado.body(),"$.id");
        assertEquals(List.of("ROLE_USER"),JsonPath.read(criado.body(),"$.roles"));
        assertEquals(204,enviar("PATCH","/usuarios/"+id+"/inativar",null,token,null).statusCode());
        assertEquals(204,enviar("PATCH","/usuarios/"+id+"/ativar",null,token,null).statusCode());
        String senha="{\"senhaAtual\":\"Usuario123!\",\"novaSenha\":\"NovaSenha123!\"}";
        assertEquals(401,enviar("PUT","/usuarios/senha",senha,null,"application/json").statusCode());
        assertEquals(204,enviar("PUT","/usuarios/senha",senha,token,"application/json").statusCode());
    }

    private URI uri(String path) {return URI.create("http://localhost:"+environment.getProperty("local.server.port")+path);}
    private HttpResponse<String> enviar(String metodo,String path,String corpo,String auth,String contentType) throws Exception {
        var request=HttpRequest.newBuilder(uri(path));
        if(auth!=null) request.header("Authorization",auth);
        if(contentType!=null) request.header("Content-Type",contentType);
        return client.send(request.method(metodo,corpo==null ? HttpRequest.BodyPublishers.noBody():HttpRequest.BodyPublishers.ofString(corpo)).build(),
                HttpResponse.BodyHandlers.ofString());
    }
}
