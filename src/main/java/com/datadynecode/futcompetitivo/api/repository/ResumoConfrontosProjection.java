package com.datadynecode.futcompetitivo.api.repository;

public interface ResumoConfrontosProjection {
    String getOrigem();
    Long getTotalPartidas();
    Long getVitoriasJogador();
    Long getVitoriasAdversario();
    Long getEmpates();
    Long getGolsJogador();
    Long getGolsAdversario();
}
