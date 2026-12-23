package com.datadynecode.futcompetitivo.api.controller;

import com.datadynecode.futcompetitivo.api.dto.JogadoresConfrontosResponse;
import com.datadynecode.futcompetitivo.api.service.JogadoresConfrontosService;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Positive;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/jogadores/{id}/confrontos")
@RequiredArgsConstructor
public class JogadoresConfrontosController {
    private final JogadoresConfrontosService service;

    @GetMapping("/{adversarioId}")
    public JogadoresConfrontosResponse buscar(@PathVariable @Positive Long id, @PathVariable @Positive Long adversarioId,
            @RequestParam(defaultValue = "0") @Min(0) int paginaCampeonatos,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int tamanhoCampeonatos,
            @RequestParam(defaultValue = "0") @Min(0) int paginaX1,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int tamanhoX1) {
        return service.buscar(id, adversarioId, paginaCampeonatos, tamanhoCampeonatos, paginaX1, tamanhoX1);
    }
}
