package com.pedidos360.pagos.service;

import com.pedidos360.pagos.exception.TransaccionFraudeException;
import com.pedidos360.pagos.model.AlertaFraude;
import com.pedidos360.pagos.repository.AlertaFraudeRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

@Service
public class AntifraudeService {
    private static final Logger log = LoggerFactory.getLogger(AntifraudeService.class);

    private final AlertaFraudeRepository alertaRepository;

    @Value("${app.antifraude.bloqueo-segundos:600}")
    private long bloqueoSegundos = 600;

    private volatile Instant bloqueadoHasta = Instant.EPOCH;

    private final Map<String, List<Instant>> intentosPorTarjeta = new ConcurrentHashMap<>();

    public AntifraudeService(AlertaFraudeRepository alertaRepository) {
        this.alertaRepository = alertaRepository;
    }

    public void verificarBloqueo() {
        if (Instant.now().isBefore(bloqueadoHasta)) {
            throw new TransaccionFraudeException(
                    "Pagos bloqueados temporalmente por alerta antifraude. Intenta en unos minutos.", null);
        }
    }

    public void verificarTransaccion(String numeroTarjeta, String usuarioId, Long pedidoId, Double monto) {
        if (numeroTarjeta == null || numeroTarjeta.isBlank()) {
            return;
        }

        String normalizada = numeroTarjeta.replaceAll("[\\s-]", "").trim();
        if (normalizada.length() < 6) {
            return;
        }

        Instant ahora = Instant.now();
        Instant ventanaLimite = ahora.minusSeconds(10);

        List<Instant> intentos = intentosPorTarjeta.compute(normalizada, (tarjeta, lista) -> {
            if (lista == null) {
                lista = new CopyOnWriteArrayList<>();
            }
            lista.removeIf(ts -> ts.isBefore(ventanaLimite));
            lista.add(ahora);
            return lista;
        });

        int cantidadIntentos = intentos.size();

        if (cantidadIntentos > 3) {
            String enmascarada = enmascararTarjeta(normalizada);
            String motivo = String.format(
                    "Alerta Antifraude: La tarjeta %s se repitió %d veces en un intervalo de 10 segundos. " +
                    "Transacción bloqueada preventivamente para evitar robos masivos.",
                    enmascarada, cantidadIntentos);

            AlertaFraude alerta = new AlertaFraude(
                    enmascarada,
                    usuarioId != null ? usuarioId : "anonimo",
                    pedidoId,
                    monto,
                    cantidadIntentos,
                    motivo
            );
            alertaRepository.save(alerta);

            bloqueadoHasta = Instant.now().plusSeconds(bloqueoSegundos);
            log.warn("Antifraude activado, pagos bloqueados {} s: {}", bloqueoSegundos, motivo);

            throw new TransaccionFraudeException(motivo, alerta);
        }
    }

    public List<AlertaFraude> listarAlertas() {
        return alertaRepository.findTop50ByOrderByFechaDesc();
    }

    public static String enmascararTarjeta(String normalizada) {
        if (normalizada == null || normalizada.length() < 4) {
            return "****";
        }
        String ultimos4 = normalizada.substring(normalizada.length() - 4);
        return "**** **** **** " + ultimos4;
    }
}
