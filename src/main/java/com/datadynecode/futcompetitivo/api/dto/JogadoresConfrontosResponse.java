package com.datadynecode.futcompetitivo.api.dto;

import com.datadynecode.futcompetitivo.api.dto.JogadorEstatisticasResponse.*;
import java.time.OffsetDateTime;
import java.util.List;

public record JogadoresConfrontosResponse(Identificacao jogador, Identificacao adversario,
        Modalidade campeonatos, Modalidade x1) {
    public record Identificacao(Long id, String nome, String apelido) {}
    public record Modalidade(Resumo resumo, Historico historico) {}
    public record Resumo(long totalPartidas, long vitoriasJogador, long vitoriasAdversario,
            long empates, long golsJogador, long golsAdversario) {}
    public record Historico(List<Partida> content, int page, int size, long totalElements, int totalPages) {}
    public record Partida(Long partidaId, OrigemPartida origem, Identificacao jogador, Identificacao adversario,
            boolean jogadorMandante, EquipeResponse equipeJogador, EquipeResponse equipeAdversario,
            int golsJogador, int golsAdversario, Penaltis penaltis, Competicao competicao,
            Fase fase, Rodada rodada, String idaOuVolta, Integer numeroPartida, OffsetDateTime dataPartida) {}
}
