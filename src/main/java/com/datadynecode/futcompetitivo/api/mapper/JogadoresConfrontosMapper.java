package com.datadynecode.futcompetitivo.api.mapper;

import com.datadynecode.futcompetitivo.api.dto.JogadoresConfrontosResponse.*;
import com.datadynecode.futcompetitivo.api.entity.Jogador;
import com.datadynecode.futcompetitivo.api.repository.PartidaEstatisticasProjection;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class JogadoresConfrontosMapper {
    private final JogadorEstatisticasMapper estatisticas;

    public Identificacao toResponse(Jogador jogador) {
        return new Identificacao(jogador.getId(), jogador.getNome(), jogador.getApelido());
    }

    public Partida toResponse(PartidaEstatisticasProjection partida, Identificacao jogador, Identificacao adversario) {
        var dados = estatisticas.toResponse(partida, jogador.id());
        return new Partida(dados.partidaId(), dados.origem(), jogador, adversario,
                jogador.id().equals(partida.getMandanteJogadorId()), dados.equipeJogador(), dados.equipeAdversario(),
                dados.golsMarcados(), dados.golsSofridos(), dados.penaltis(), dados.competicao(),
                dados.fase(), dados.rodada(), dados.idaOuVolta(), dados.numeroPartida(), dados.dataPartida());
    }
}
