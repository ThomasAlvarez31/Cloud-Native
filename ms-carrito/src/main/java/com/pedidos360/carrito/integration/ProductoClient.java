package com.pedidos360.carrito.integration;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestTemplate;

@Component
public class ProductoClient {
    private static final Logger log = LoggerFactory.getLogger(ProductoClient.class);

    private final RestTemplate rest;
    private final String baseUrl;

    public ProductoClient(@Value("${app.productos.url}") String baseUrl) {
        this.baseUrl = baseUrl;
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(3000);
        factory.setReadTimeout(5000);
        this.rest = new RestTemplate(factory);
    }

    public ProductoInfo buscarProducto(Long productoId) {
        if (productoId == null) {
            throw new IllegalArgumentException("Debe indicar un producto");
        }
        try {
            ProductoInfo producto = rest.getForObject(baseUrl + "/" + productoId, ProductoInfo.class);
            if (producto == null) {
                throw new java.util.NoSuchElementException("Producto no encontrado en ms-productos: " + productoId);
            }
            return producto;
        } catch (org.springframework.web.client.HttpClientErrorException.NotFound e) {
            throw new java.util.NoSuchElementException("Producto no encontrado en ms-productos: " + productoId);
        } catch (RestClientException e) {
            log.error("ms-productos no responde ({}): {}", baseUrl, e.getMessage());
            throw new IllegalStateException(
                    "No se pudo verificar el producto en ms-productos. Intenta nuevamente.", e);
        }
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record ProductoInfo(Long id, String nombre, String categoria, Double precio, Integer stock,
                               String imagenUrl) {
        public boolean conStockDisponible(int cantidadDeseada) {
            return stock == null || stock >= cantidadDeseada;
        }
    }
}
