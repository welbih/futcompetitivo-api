package com.datadynecode.futcompetitivo.api.service;

import com.datadynecode.futcompetitivo.api.dto.JogadoresConfrontosResponse;
import com.datadynecode.futcompetitivo.api.dto.JogadoresConfrontosResponse.*;
import com.datadynecode.futcompetitivo.api.dto.JogadorEstatisticasResponse.Penaltis;
import com.datadynecode.futcompetitivo.api.dto.OrigemPartida;
import com.datadynecode.futcompetitivo.api.entity.*;
import com.datadynecode.futcompetitivo.api.entity.Partida;
import com.datadynecode.futcompetitivo.api.suporte.HistoricoJogadorFixture;
import jakarta.persistence.EntityManager;
import java.util.*;
import org.hibernate.SessionFactory;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(properties={"spring.jpa.show-sql=false","spring.jpa.properties.hibernate.generate_statistics=true",
        "logging.level.org.hibernate.stat=OFF","logging.level.org.hibernate.engine.internal.StatisticalLoggingSessionEventListener=OFF"})
@ActiveProfiles("test")
@Transactional
class JogadoresConfrontosServiceTests {
    @Autowired EntityManager em;
    @Autowired JogadoresConfrontosService service;
    HistoricoJogadorFixture f;
    @BeforeEach void preparar() { f=new HistoricoJogadorFixture(em); }

    @Test
    void semHistoricoRetornaModalidadesVaziasEResumosZerados() {
        var r=buscar(0,20,0,20);
        assertEquals(new Identificacao(f.jogador.getId(),"Ana","A10"),r.jogador());
        assertEquals(new Identificacao(f.rivalUm.getId(),"Bruno","B9"),r.adversario());
        for(var modalidade:List.of(r.campeonatos(),r.x1())) {
            assertEquals(new Resumo(0,0,0,0,0,0),modalidade.resumo());
            assertEquals(new Historico(List.of(),0,20,0,0),modalidade.historico());
        }
    }

    @Test
    void validaIdsEPaginacaoENaoEncontrado() {
        assertEquals(400,assertThrows(ResponseStatusException.class,()->service.buscar(f.jogador.getId(),f.jogador.getId(),0,20,0,20)).getStatusCode().value());
        assertEquals(404,assertThrows(ResponseStatusException.class,()->service.buscar(Long.MAX_VALUE,f.rivalUm.getId(),0,20,0,20)).getStatusCode().value());
        var ausente=assertThrows(ResponseStatusException.class,()->service.buscar(f.jogador.getId(),Long.MAX_VALUE,0,20,0,20));
        assertEquals(404,ausente.getStatusCode().value());
        assertEquals("Jogador nao encontrado: "+Long.MAX_VALUE,ausente.getReason());
        for(int[] pagina:List.of(new int[]{-1,20,0,20},new int[]{0,0,0,20},new int[]{0,101,0,20},
                new int[]{0,20,-1,20},new int[]{0,20,0,0},new int[]{0,20,0,101}))
            assertEquals(400,assertThrows(ResponseStatusException.class,()->service.buscar(f.jogador.getId(),f.rivalUm.getId(),
                    pagina[0],pagina[1],pagina[2],pagina[3])).getStatusCode().value());
    }

    @Test
    void paginacaoIndependenteMantemResumoCompletoEOrdenacaoDeterministica() {
        var campeonatos=new ArrayList<Long>(); var x1=new ArrayList<Long>();
        for(int i=0;i<7;i++) campeonatos.add(f.campeonato(f.dois,i%2==0,i<4?1:i==4?2:0,i<4?0:i==4?2:3).getId());
        x1.add(f.x1(f.dois,true,4,1).getId()); x1.add(f.x1(f.dois,false,1,1).getId());
        x1.add(f.x1(f.dois,true,0,0).getId()); x1.add(f.x1(f.dois,false,1,3).getId()); x1.add(f.x1(f.dois,true,0,2).getId());
        var r=buscar(1,2,0,3);
        assertEquals(new Resumo(7,4,2,1,6,8),r.campeonatos().resumo());
        assertEquals(new Resumo(5,1,2,2,6,7),r.x1().resumo());
        assertEquals(List.of(campeonatos.get(4),campeonatos.get(3)),ids(r.campeonatos()));
        assertEquals(List.of(x1.get(4),x1.get(3),x1.get(2)),ids(r.x1()));
        assertEquals(1,r.campeonatos().historico().page()); assertEquals(2,r.campeonatos().historico().size());
        assertEquals(7,r.campeonatos().historico().totalElements()); assertEquals(4,r.campeonatos().historico().totalPages());
        assertEquals(0,r.x1().historico().page()); assertEquals(3,r.x1().historico().size());
        assertEquals(5,r.x1().historico().totalElements()); assertEquals(2,r.x1().historico().totalPages());
        var outra=buscar(0,1,1,2);
        assertEquals(r.campeonatos().resumo(),outra.campeonatos().resumo()); assertEquals(r.x1().resumo(),outra.x1().resumo());
        assertEquals(List.of(campeonatos.getLast()),ids(outra.campeonatos())); assertEquals(List.of(x1.get(2),x1.get(1)),ids(outra.x1()));
        var fora=buscar(Integer.MAX_VALUE,100,99,2);
        assertTrue(fora.campeonatos().historico().content().isEmpty()); assertTrue(fora.x1().historico().content().isEmpty());
        assertEquals(r.campeonatos().resumo(),fora.campeonatos().resumo()); assertEquals(r.x1().resumo(),fora.x1().resumo());
        assertEquals(Integer.MAX_VALUE,fora.campeonatos().historico().page());
    }

    @Test
    void idaEVoltaNaoDuplicamPartidasEReutilizamContextoEPenaltis() {
        f.fase.setTipo(TipoFase.ELIMINATORIA);
        var confronto=new Confronto(); confronto.setTipo(TipoConfronto.IDA_E_VOLTA);
        confronto.setParticipanteUm(f.um); confronto.setParticipanteDois(f.dois); f.fase.getConfrontos().add(confronto); em.persist(confronto);
        var ida=f.campeonato(f.dois,true,3,0); var volta=f.campeonato(f.dois,false,1,4);
        volta.getResultado().setPenaltisMandante(5); volta.getResultado().setPenaltisVisitante(4);
        confronto.getPartidas().add(ida); confronto.getPartidas().add(volta);
        var empate=f.x1(f.dois,false,2,2); empate.getResultado().setPenaltisMandante(4); empate.getResultado().setPenaltisVisitante(5);
        var r=buscar(0,20,0,20);
        assertEquals(new Resumo(2,1,1,0,4,4),r.campeonatos().resumo());
        assertEquals(new Resumo(1,0,0,1,2,2),r.x1().resumo());
        assertEquals(List.of(volta.getId(),ida.getId()),ids(r.campeonatos()));
        var jogo=r.campeonatos().historico().content().getFirst();
        assertEquals("VOLTA",jogo.idaOuVolta()); assertFalse(jogo.jogadorMandante());
        assertEquals(new Penaltis(4,5),jogo.penaltis());
        assertEquals("SEMIFINAL",jogo.fase().etapa().codigo());
        assertEquals(f.rodada.getId(),jogo.rodada().id()); assertEquals(f.fase.getId(),jogo.fase().id());
        assertEquals(f.campeonato.getId(),jogo.competicao().id()); assertEquals(2026,jogo.competicao().edicao());
        assertEquals("Liga da Vila",jogo.competicao().organizacao().nome());
        assertEquals("IDA",r.campeonatos().historico().content().getLast().idaOuVolta());
        assertTrue(r.campeonatos().historico().content().getLast().jogadorMandante());
        var pessoal=r.x1().historico().content().getFirst();
        assertEquals(empate.getX1().getId(),pessoal.competicao().id()); assertEquals(1,pessoal.numeroPartida());
        assertNull(pessoal.fase()); assertNull(pessoal.rodada()); assertNull(pessoal.competicao().organizacao());
        assertNull(pessoal.competicao().edicao()); assertEquals(new Penaltis(5,4),pessoal.penaltis());
        assertTrue(r.campeonatos().historico().content().stream().allMatch(p -> p.dataPartida()==null)); assertNull(pessoal.dataPartida());
        var reverso=service.buscar(f.rivalUm.getId(),f.jogador.getId(),0,20,0,20);
        assertEquals(new Penaltis(5,4),reverso.campeonatos().historico().content().getFirst().penaltis());
        assertTrue(reverso.campeonatos().historico().content().getFirst().jogadorMandante());
        assertEquals(r.jogador(),reverso.adversario()); assertEquals(r.adversario(),reverso.jogador());
    }

    @Test
    void incluiInativosTrocaDeEquipesMandosEExcluiOutrosAdversarios() {
        f.campeonato(f.dois,true,3,1);
        var equipeA=new Equipe(); equipeA.setNome("Nova equipe"); em.persist(equipeA);
        var equipeB=new Equipe(); equipeB.setNome("Outra equipe"); equipeB.setLogoUrl("https://example.com/outra.png"); em.persist(equipeB);
        var jogador=new Participante(); jogador.setJogador(f.jogador); jogador.setEquipe(equipeA); em.persist(jogador);
        var rival=new Participante(); rival.setJogador(f.rivalUm); rival.setEquipe(equipeB); em.persist(rival);
        var pessoal=f.x1(f.dois,false,4,1); pessoal.setMandante(rival); pessoal.setVisitante(jogador);
        pessoal.getX1().setParticipanteUm(jogador); pessoal.getX1().setParticipanteDois(rival);
        f.campeonato(f.tres,true,99,0); f.x1(f.tres,false,99,0);
        f.jogador.setAtivo(false); f.rivalUm.setAtivo(false); f.um.setAtivo(false); f.dois.setAtivo(false);
        f.equipeJogador.setAtivo(false); f.equipeRival.setAtivo(false); f.campeonato.getOrganizacao().setAtivo(false);
        var r=buscar(0,20,0,20);
        assertEquals(new Resumo(1,1,0,0,3,1),r.campeonatos().resumo()); assertEquals(new Resumo(1,1,0,0,4,1),r.x1().resumo());
        var jogo=r.x1().historico().content().getFirst();
        assertEquals(equipeA.getId(),jogo.equipeJogador().id()); assertNull(jogo.equipeJogador().logoUrl());
        assertEquals(equipeB.getLogoUrl(),jogo.equipeAdversario().logoUrl());
        assertEquals(r.jogador(),jogo.jogador()); assertEquals(r.adversario(),jogo.adversario());
        assertFalse(r.campeonatos().historico().content().getFirst().equipeJogador().ativo());
        var reverso=service.buscar(f.rivalUm.getId(),f.jogador.getId(),0,20,0,20);
        assertEquals(new Resumo(1,0,1,0,1,3),reverso.campeonatos().resumo());
        assertEquals(new Resumo(1,0,1,0,1,4),reverso.x1().resumo());
        assertEquals(equipeB.getId(),reverso.x1().historico().content().getFirst().equipeJogador().id());
    }

    @Test
    void ignoraCanceladasPendentesResultadosInvalidosEFolgas() {
        for(var status:List.of(StatusPartida.CANCELADA,StatusPartida.AGENDADA,StatusPartida.EM_ANDAMENTO)) {
            f.campeonato(f.dois,true,99,0).setStatus(status); f.x1(f.dois,false,99,0).setStatus(status);
        }
        f.campeonato(f.dois,true,1,0).setResultado(null); f.x1(f.dois,true,1,0).setResultado(null);
        f.campeonato(f.dois,true,-1,0); f.x1(f.dois,false,0,-1);
        var folga=new Confronto(); folga.setParticipanteUm(f.um); f.fase.getConfrontos().add(folga); em.persist(folga);
        f.rodada.setFolga(f.um);
        var r=buscar(0,20,0,20);
        assertEquals(new Resumo(0,0,0,0,0,0),r.campeonatos().resumo()); assertEquals(r.campeonatos(),r.x1());
    }

    @Test
    void terceiraColocacaoEWoFinalizadoMantemContextoSemDuplicacao() {
        f.fase.setTipo(TipoFase.ELIMINATORIA);
        var terceiro=new Confronto(); terceiro.setTipo(TipoConfronto.JOGO_UNICO); terceiro.setTerceiroLugar(true);
        terceiro.setParticipanteUm(f.um); terceiro.setParticipanteDois(f.dois); f.fase.getConfrontos().add(terceiro); em.persist(terceiro);
        var partida=f.campeonato(f.dois,true,0,3); partida.setWo(true); terceiro.getPartidas().add(partida);
        var r=buscar(0,20,0,20);
        assertEquals(new Resumo(1,0,1,0,0,3),r.campeonatos().resumo());
        var jogo=r.campeonatos().historico().content().getFirst();
        assertEquals("TERCEIRO_LUGAR",jogo.fase().etapa().codigo()); assertEquals("JOGO_UNICO",jogo.idaOuVolta());
        assertEquals(1,r.campeonatos().historico().totalElements()); assertTrue(r.x1().historico().content().isEmpty());
    }

    @Test
    void correcaoDePlacarRefleteNaProximaConsulta() {
        var p=f.campeonato(f.dois,true,3,0); var x=f.x1(f.dois,false,2,2);
        var antes=buscar(0,20,0,20);
        em.find(Partida.class,p.getId()).setResultado(new Resultado(false,0,4,null,null));
        em.find(Partida.class,x.getId()).setStatus(StatusPartida.CANCELADA);
        var depois=buscar(0,20,0,20);
        assertEquals(new Resumo(1,1,0,0,3,0),antes.campeonatos().resumo());
        assertEquals(new Resumo(1,0,1,0,0,4),depois.campeonatos().resumo());
        assertEquals(0,depois.campeonatos().historico().content().getFirst().golsJogador());
        assertTrue(depois.x1().historico().content().isEmpty()); assertEquals(0,depois.x1().resumo().totalPartidas());
    }

    @Test
    void consultaPaginadaNaoCarregaEntidadesDePartidasNemFazNMaisUm() {
        for(int i=0;i<35;i++) f.campeonato(f.dois,true,1,0);
        for(int i=0;i<25;i++) f.x1(f.dois,false,0,1);
        em.flush(); em.clear();
        var statistics=em.getEntityManagerFactory().unwrap(SessionFactory.class).getStatistics(); statistics.clear();
        var r=service.buscar(f.jogador.getId(),f.rivalUm.getId(),0,2,1,3);
        assertEquals(35,r.campeonatos().resumo().totalPartidas()); assertEquals(25,r.x1().resumo().totalPartidas());
        assertEquals(2,r.campeonatos().historico().content().size()); assertEquals(3,r.x1().historico().content().size());
        assertTrue(statistics.getPrepareStatementCount()<=5,"Duas identificacoes, um resumo por modalidade e duas paginas: no maximo cinco instrucoes SQL.");
        assertEquals(2,statistics.getEntityLoadCount());
    }

    private JogadoresConfrontosResponse buscar(int paginaCampeonatos,int tamanhoCampeonatos,int paginaX1,int tamanhoX1) {
        em.flush(); em.clear();
        return service.buscar(f.jogador.getId(),f.rivalUm.getId(),paginaCampeonatos,tamanhoCampeonatos,paginaX1,tamanhoX1);
    }
    private List<Long> ids(Modalidade modalidade) {return modalidade.historico().content().stream().map(JogadoresConfrontosResponse.Partida::partidaId).toList();}
}
