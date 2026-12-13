package com.pedidos360.pagos.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestTemplate;

import java.util.LinkedHashMap;
import java.util.Map;

@Service
public class WebpayService {
    private static final Logger log = LoggerFactory.getLogger(WebpayService.class);
    private static final String RUTA = "/rswebpaytransaction/api/webpay/v1.2/transactions";

    public record WebpayInitResult(String token, String url) {}
    public record WebpayCommitResult(String token, String status, Double amount, String buyOrder, String authorizationCode) {}

    private final RestTemplate http = new RestTemplate();

    private final String baseUrl;
    private final String codigoComercio;
    private final String llaveSecreta;

    public WebpayService(
            @Value("${app.webpay.base-url:https://webpay3gint.transbank.cl}") String baseUrl,
            @Value("${app.webpay.commerce-code:597055555532}") String codigoComercio,
            @Value("${app.webpay.api-key:579B532A7440BB0C9079DED94D31EA1615BACEB56610332264630D42D0A36B1C}") String llaveSecreta) {
        this.baseUrl = baseUrl;
        this.codigoComercio = codigoComercio;
        this.llaveSecreta = llaveSecreta;
    }

    @SuppressWarnings("unchecked")
    public WebpayInitResult iniciarTransaccion(Long pedidoId, Double monto, String returnUrl) {
        if (pedidoId == null) {
            throw new IllegalArgumentException("Debe indicar el pedido a pagar");
        }
        if (monto == null || monto <= 0) {
            throw new IllegalArgumentException("El monto a pagar debe ser mayor a 0");
        }

        Map<String, Object> cuerpo = new LinkedHashMap<>();
        cuerpo.put("buy_order", "OC" + pedidoId + "T" + Long.toString(System.currentTimeMillis(), 36));
        cuerpo.put("session_id", "S" + pedidoId);
        cuerpo.put("amount", Math.round(monto));
        cuerpo.put("return_url", returnUrl);

        Map<String, Object> respuesta = llamar(baseUrl + RUTA, HttpMethod.POST, cuerpo);
        String token = String.valueOf(respuesta.get("token"));
        String url = String.valueOf(respuesta.get("url"));
        log.info("Webpay: transacción creada [pedido={}, monto={}]", pedidoId, monto);
        return new WebpayInitResult(token, url);
    }

    @SuppressWarnings("unchecked")
    public WebpayCommitResult confirmarTransaccion(String token) {
        if (token == null || token.isBlank()) {
            throw new IllegalArgumentException("Falta el token de Webpay");
        }

        Map<String, Object> r = llamar(baseUrl + RUTA + "/" + token, HttpMethod.PUT, null);

        boolean aprobada = "AUTHORIZED".equals(r.get("status"))
                && r.get("response_code") instanceof Number codigo
                && codigo.intValue() == 0;

        Double monto = r.get("amount") instanceof Number n ? n.doubleValue() : 0.0;
        String ordenCompra = String.valueOf(r.get("buy_order"));
        String autorizacion = r.get("authorization_code") != null ? r.get("authorization_code").toString() : null;

        log.info("Webpay: transacción {} [orden={}]", aprobada ? "autorizada" : "rechazada", ordenCompra);
        return new WebpayCommitResult(token, aprobada ? "AUTHORIZED" : "FAILED", monto, ordenCompra, autorizacion);
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private Map<String, Object> llamar(String url, HttpMethod metodo, Map<String, Object> cuerpo) {
        HttpHeaders cabeceras = new HttpHeaders();
        cabeceras.set("Tbk-Api-Key-Id", codigoComercio);
        cabeceras.set("Tbk-Api-Key-Secret", llaveSecreta);
        cabeceras.setContentType(MediaType.APPLICATION_JSON);

        try {
            Map respuesta = http.exchange(url, metodo, new HttpEntity<>(cuerpo, cabeceras), Map.class).getBody();
            if (respuesta == null) {
                throw new IllegalStateException("Transbank respondió sin contenido");
            }
            return (Map<String, Object>) respuesta;
        } catch (RestClientException e) {
            throw new IllegalStateException("Error al comunicarse con Transbank: " + e.getMessage(), e);
        }
    }
}
