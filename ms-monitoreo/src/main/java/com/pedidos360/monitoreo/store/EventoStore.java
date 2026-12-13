package com.pedidos360.monitoreo.store;

import com.pedidos360.monitoreo.model.EventoMonitor;
import org.springframework.stereotype.Component;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

@Component
public class EventoStore {
    public static final int LIMITE_EN_MEMORIA = 500;

    private final Deque<EventoMonitor> eventos = new ArrayDeque<>();
    private final Map<String, Long> porTipo = new ConcurrentHashMap<>();

    private long totalRecibidos;
    private EventoMonitor ultimoEvento;

    public synchronized void registrar(EventoMonitor evento) {
        totalRecibidos++;
        ultimoEvento = evento;
        porTipo.merge(evento.tipo() == null ? "DESCONOCIDO" : evento.tipo(), 1L, Long::sum);

        eventos.addFirst(evento);
        while (eventos.size() > LIMITE_EN_MEMORIA) {
            eventos.removeLast();
        }
    }

    public synchronized List<EventoMonitor> listar(String tipo) {
        if (tipo == null || tipo.isBlank()) {
            return List.copyOf(eventos);
        }
        String filtro = tipo.trim().toUpperCase(Locale.ROOT);
        return eventos.stream()
                .filter(e -> filtro.equals(e.tipo()))
                .toList();
    }

    public synchronized Estadisticas estadisticas() {
        return new Estadisticas(totalRecibidos, eventos.size(), Map.copyOf(porTipo), ultimoEvento);
    }

    public record Estadisticas(
            long totalRecibidos,
            int retenidosEnMemoria,
            Map<String, Long> porTipo,
            EventoMonitor ultimoEvento) {
    }
}
