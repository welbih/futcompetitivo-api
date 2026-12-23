package com.datadynecode.futcompetitivo.api.service;

import com.datadynecode.futcompetitivo.api.dto.JogadoresConfrontosResponse;
import com.datadynecode.futcompetitivo.api.dto.JogadoresConfrontosResponse.*;
import com.datadynecode.futcompetitivo.api.dto.OrigemPartida;
import com.datadynecode.futcompetitivo.api.mapper.JogadoresConfrontosMapper;
import com.datadynecode.futcompetitivo.api.repository.JogadorRepository;
import com.datadynecode.futcompetitivo.api.repository.PartidaRepository;
import java.util.EnumMap;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
public class JogadoresConfrontosService {
    private static final Resumo ZERO = new Resumo(0, 0, 0, 0, 0, 0);
    private final JogadorRepository jogadores;
    private final PartidaRepository partidas;
    private final JogadoresConfrontosMapper mapper;

    public JogadoresConfrontosResponse buscar(Long jogadorId, Long adversarioId,
            int paginaCampeonatos, int tamanhoCampeonatos, int paginaX1, int tamanhoX1) {
        exigir(jogadorId != null && jogadorId > 0 && adversarioId != null && adversarioId > 0, "Informe IDs positivos dos jogadores.");
        exigir(!jogadorId.equals(adversarioId), "Os jogadores do confronto devem ser diferentes.");
        validarPaginacao(paginaCampeonatos, tamanhoCampeonatos);
        validarPaginacao(paginaX1, tamanhoX1);
        var jogador = identificar(jogadorId);
        var adversario = identificar(adversarioId);
        var resumos = new EnumMap<OrigemPartida, Resumo>(OrigemPartida.class);
        for (var r : partidas.resumirConfrontos(jogadorId, adversarioId, OrigemPartida.TODOS.name()))
            resumos.put(OrigemPartida.valueOf(r.getOrigem()), new Resumo(r.getTotalPartidas(), r.getVitoriasJogador(),
                    r.getVitoriasAdversario(), r.getEmpates(), r.getGolsJogador(), r.getGolsAdversario()));
        return new JogadoresConfrontosResponse(jogador, adversario,
                modalidade(jogador, adversario, OrigemPartida.CAMPEONATO, resumos.getOrDefault(OrigemPartida.CAMPEONATO, ZERO), paginaCampeonatos, tamanhoCampeonatos),
                modalidade(jogador, adversario, OrigemPartida.X1, resumos.getOrDefault(OrigemPartida.X1, ZERO), paginaX1, tamanhoX1));
    }

    private Identificacao identificar(Long id) {
        return mapper.toResponse(jogadores.findById(id).orElseThrow(() ->
                new ResponseStatusException(HttpStatus.NOT_FOUND, "Jogador nao encontrado: " + id)));
    }

    private Modalidade modalidade(Identificacao jogador, Identificacao adversario, OrigemPartida origem,
            Resumo resumo, int pagina, int tamanho) {
        var pageable = PageRequest.of(pagina, tamanho);
        List<Partida> content = List.of();
        if (pageable.getOffset() < resumo.totalPartidas()) {
            exigir(pageable.getOffset() <= Integer.MAX_VALUE, "A posição solicitada excede o limite de paginação.");
            content = partidas.buscarConfrontosPaginados(jogador.id(), adversario.id(), origem.name(), pageable).stream()
                    .map(p -> mapper.toResponse(p, jogador, adversario)).toList();
        }
        var page = new PageImpl<>(content, pageable, resumo.totalPartidas());
        return new Modalidade(resumo, new Historico(content, pagina, tamanho, resumo.totalPartidas(), page.getTotalPages()));
    }

    private void validarPaginacao(int pagina, int tamanho) {
        exigir(pagina >= 0 && tamanho >= 1 && tamanho <= 100, "Use página a partir de zero e tamanho entre 1 e 100.");
    }
    private void exigir(boolean condicao, String mensagem) {
        if (!condicao) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, mensagem);
    }
}
