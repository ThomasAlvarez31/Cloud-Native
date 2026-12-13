#!/usr/bin/env python3
"""Crea en un HTTP API de API Gateway las rutas del backend o del frontend de Pedidos360.

Uso (AWS CloudShell, con boto3):
    export AWS_PAGER=""
    python3 sincronizar_rutas.py backend  --api-id <id> --core <ip> --pagos <ip>            # solo muestra el plan
    python3 sincronizar_rutas.py backend  --api-id <id> --core <ip> --pagos <ip> --aplicar
    python3 sincronizar_rutas.py frontend --api-id <id> --frontend <ip> --aplicar

Cada ruta se crea explícita (sin {proxy+}) y es idempotente: las que ya existen se omiten.
"""
import argparse
import sys

CORE, PAGOS = "core", "pagos"

RUTAS_BACKEND = [
    ("GET", "/productos", CORE, 8081),
    ("POST", "/productos", CORE, 8081),
    ("GET", "/productos/categorias", CORE, 8081),
    ("GET", "/productos/{id}", CORE, 8081),
    ("PUT", "/productos/{id}", CORE, 8081),
    ("DELETE", "/productos/{id}", CORE, 8081),
    ("GET", "/usuarios", CORE, 8082),
    ("GET", "/usuarios/me", CORE, 8082),
    ("GET", "/usuarios/{id}", CORE, 8082),
    ("PUT", "/usuarios/{id}/rol", CORE, 8082),
    ("GET", "/carrito", CORE, 8083),
    ("POST", "/carrito/items", CORE, 8083),
    ("PUT", "/carrito/items/{itemId}", CORE, 8083),
    ("DELETE", "/carrito/items/{itemId}", CORE, 8083),
    ("POST", "/carrito/checkout", CORE, 8083),
    ("GET", "/pedidos", CORE, 8083),
    ("GET", "/pedidos/{id}", CORE, 8083),
    ("PUT", "/pedidos/{id}/estado", CORE, 8083),
    ("POST", "/pagos", PAGOS, 8085),
    ("POST", "/pagos/procesar", PAGOS, 8085),
    ("GET", "/pagos/pedido/{pedidoId}", PAGOS, 8085),
    ("GET", "/pagos/alertas-fraude", PAGOS, 8085),
    ("POST", "/pagos/webpay/iniciar", PAGOS, 8085),
    ("POST", "/pagos/webpay/confirmar", PAGOS, 8085),
    ("GET", "/analytics/recomendaciones", PAGOS, 8086),
    ("GET", "/analytics/metricas-en-vivo", PAGOS, 8086),
    ("POST", "/analytics/eventos", PAGOS, 8086),
    ("GET", "/monitoreo/eventos", PAGOS, 8086),
    ("GET", "/monitoreo/estadisticas", PAGOS, 8086),
]

RUTAS_FRONTEND = [
    ("GET", "/", "frontend", 80),
    ("GET", "/{archivo}", "frontend", 80),
]


def main():
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("destino", choices=["backend", "frontend"])
    ap.add_argument("--api-id", required=True)
    ap.add_argument("--core")
    ap.add_argument("--pagos")
    ap.add_argument("--frontend")
    ap.add_argument("--region", default="us-east-1")
    ap.add_argument("--aplicar", action="store_true", help="sin esta opción solo se imprime el plan")
    a = ap.parse_args()

    hosts = {CORE: a.core, PAGOS: a.pagos, "frontend": a.frontend}
    rutas = RUTAS_BACKEND if a.destino == "backend" else RUTAS_FRONTEND
    faltan = {h for _, _, h, _ in rutas if not hosts[h]}
    if faltan:
        sys.exit("Falta indicar --" + ", --".join(sorted(faltan)))

    cliente = None
    existentes = set()
    if a.aplicar:
        import boto3
        cliente = boto3.client("apigatewayv2", region_name=a.region)
        pagina = cliente.get_routes(ApiId=a.api_id)
        existentes = {r["RouteKey"] for r in pagina["Items"]}
        while pagina.get("NextToken"):
            pagina = cliente.get_routes(ApiId=a.api_id, NextToken=pagina["NextToken"])
            existentes |= {r["RouteKey"] for r in pagina["Items"]}

    for metodo, ruta, host, puerto in rutas:
        clave = f"{metodo} {ruta}"
        destino = f"http://{hosts[host]}:{puerto}{ruta}"
        if clave in existentes:
            print(f"= {clave} (ya existe)")
            continue
        print(f"+ {clave} -> {destino}")
        if cliente:
            integracion = cliente.create_integration(
                ApiId=a.api_id,
                IntegrationType="HTTP_PROXY",
                IntegrationMethod=metodo,
                IntegrationUri=destino,
                PayloadFormatVersion="1.0",
            )
            cliente.create_route(
                ApiId=a.api_id,
                RouteKey=clave,
                Target=f"integrations/{integracion['IntegrationId']}",
            )

    if not a.aplicar:
        print("\nPlan mostrado. Agrega --aplicar para crear las rutas.")


if __name__ == "__main__":
    main()
