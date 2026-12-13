import { Component, OnInit } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { Router, RouterLink } from '@angular/router';
import { MsalService } from '@azure/msal-angular';
import { CarritoService } from '../../services/carrito.service';
import { PagoService, SolicitudPago } from '../../services/pago.service';
import { ToastService } from '../../services/toast.service';
import { Carrito, ItemCarrito } from '../../models/carrito.model';
import {
  ETIQUETAS_METODO_PAGO,
  EstadoPago,
  MetodoPago,
  Pedido
} from '../../models/pedido.model';
import { IMAGEN_POR_DEFECTO, mensajeDeError } from '../../shared/utilidades';

type Resultado = 'aprobado' | 'rechazado' | 'fraude' | 'fallo';

interface TarjetaDemo {
  numero: string;
  titular: string;
  vencimiento: string;
  cvv: string;
}

@Component({
  selector: 'app-checkout',
  standalone: true,
  imports: [CommonModule, FormsModule, RouterLink],
  templateUrl: './checkout.component.html'
})
export class CheckoutComponent implements OnInit {
  carrito: Carrito | null = null;
  cargando = true;
  error: string | null = null;

  metodoPago: MetodoPago = 'TARJETA_CREDITO';
  tarjeta: TarjetaDemo = { numero: '4111 1111 1111 1111', titular: 'Matias Gonzalez', vencimiento: '12/28', cvv: '123' };
  simularRechazo = false;

  procesando = false;
  pedido: Pedido | null = null;
  resultado: Resultado | null = null;
  errorPago: string | null = null;

  readonly metodos: MetodoPago[] = ['TARJETA_CREDITO', 'TARJETA_DEBITO', 'TRANSFERENCIA', 'WEBPAY'];
  readonly etiquetas = ETIQUETAS_METODO_PAGO;
  readonly imagenDefecto = IMAGEN_POR_DEFECTO;

  webpayToken: string | null = null;
  private correoGuardado: string | undefined;

  constructor(
    private carritoService: CarritoService,
    private pagoService: PagoService,
    private toastService: ToastService,
    private router: Router,
    private msalService: MsalService
  ) {}

  ngOnInit(): void {
    this.revisarRetornoWebpay();
    this.carritoService.obtenerCarrito().subscribe({
      next: (carrito) => {
        this.carrito = carrito;
        this.cargando = false;
        if (carrito.items.length === 0 && !this.pedido) {
          this.error = 'Tu carrito está vacío. Agrega productos antes de continuar.';
        }
      },
      error: (err) => {
        this.error = mensajeDeError(err, 'No se pudo cargar el carrito.');
        this.cargando = false;
      }
    });
  }

  get items(): ItemCarrito[] {
    return this.carrito?.items ?? [];
  }

  get total(): number {
    return this.items.reduce((acc, i) => acc + i.precioUnitario * i.cantidad, 0);
  }

  get esTarjeta(): boolean {
    return this.metodoPago === 'TARJETA_CREDITO' || this.metodoPago === 'TARJETA_DEBITO';
  }

  get formularioTarjetaValido(): boolean {
    const digitos = this.tarjeta.numero.replace(/\s/g, '');
    const vence = this.tarjeta.vencimiento.trim();
    return digitos.length === 16
      && this.tarjeta.titular.trim().length >= 3
      && /^\d{2}\/\d{2}$/.test(vence)
      && this.tarjeta.cvv.trim().length === 3;
  }

  get puedePagar(): boolean {
    if (this.procesando || !this.metodoPago) {
      return false;
    }
    if (this.esTarjeta && !this.formularioTarjetaValido) {
      return false;
    }
    return this.total > 0 || !!this.pedido;
  }

  formatearNumero(): void {
    const digitos = this.tarjeta.numero.replace(/\D/g, '').slice(0, 16);
    this.tarjeta.numero = digitos.replace(/(.{4})/g, '$1 ').trim();
  }

  formatearVencimiento(): void {
    const digitos = this.tarjeta.vencimiento.replace(/\D/g, '').slice(0, 4);
    this.tarjeta.vencimiento = digitos.length > 2
      ? `${digitos.slice(0, 2)}/${digitos.slice(2)}`
      : digitos;
  }

  confirmar(): void {
    if (this.procesando) return;
    if (!this.metodoPago) {
      this.errorPago = 'Selecciona un método de pago para continuar.';
      return;
    }
    if (this.esTarjeta && !this.formularioTarjetaValido) {
      this.errorPago = 'Revisa los datos de la tarjeta.';
      return;
    }

    this.errorPago = null;

    if (this.pedido) {
      this.procesarPagoDirecto(this.pedido.id, this.pedido.total);
      return;
    }

    this.procesando = true;
    this.carritoService.checkout(this.metodoPago).subscribe({
      next: (pedido) => {
        this.pedido = pedido;
        this.carritoService.obtenerCarrito().subscribe({ next: (c) => (this.carrito = c), error: () => {} });
        this.procesarPagoDirecto(pedido.id, pedido.total);
      },
      error: (err) => {
        this.procesando = false;
        this.resultado = 'fallo';
        this.errorPago = mensajeDeError(err, 'No se pudo registrar el pedido en ms-carrito.');
        this.toastService.error(this.errorPago);
      }
    });
  }

  private irAWebpay(pedidoId: number, monto: number): void {
    this.procesando = true;
    this.pagoService.iniciarWebpay(pedidoId, monto).subscribe({
      next: (res) => {
        sessionStorage.setItem('webpay', JSON.stringify({ pedido: this.pedido, email: this.correoCliente() }));
        const form = document.createElement('form');
        form.method = 'POST';
        form.action = res.url;
        const campo = document.createElement('input');
        campo.type = 'hidden';
        campo.name = 'token_ws';
        campo.value = res.token;
        form.appendChild(campo);
        document.body.appendChild(form);
        form.submit();
      },
      error: (err) => {
        this.procesando = false;
        this.resultado = 'fallo';
        this.errorPago = mensajeDeError(err, 'No se pudo iniciar el pago con Webpay.');
        this.toastService.error(this.errorPago);
      }
    });
  }

  private revisarRetornoWebpay(): void {
    const params = new URLSearchParams(window.location.search);
    const token = params.get('token_ws');
    const anulado = params.has('TBK_TOKEN') || params.has('TBK_ORDEN_COMPRA');
    if (!token && !anulado) {
      return;
    }
    window.history.replaceState({}, '', window.location.pathname);

    let guardado: { pedido: Pedido | null; email?: string } | null = null;
    try {
      guardado = JSON.parse(sessionStorage.getItem('webpay') ?? 'null');
      sessionStorage.removeItem('webpay');
    } catch {
      guardado = null;
    }
    if (!guardado?.pedido) {
      this.resultado = 'fallo';
      this.errorPago = 'No se encontró el pedido asociado al pago de Webpay.';
      return;
    }

    this.pedido = guardado.pedido;
    this.correoGuardado = guardado.email;
    this.metodoPago = 'WEBPAY';

    if (anulado || !token) {
      this.resultado = 'rechazado';
      this.errorPago = 'El pago en Webpay fue anulado o expiró.';
      this.toastService.error(this.errorPago);
      return;
    }

    this.webpayToken = token;
    this.procesarPagoDirecto(this.pedido.id, this.pedido.total);
  }

  private correoCliente(): string | undefined {
    const cuenta = this.msalService.instance.getActiveAccount();
    return cuenta?.username && cuenta.username.includes('@') ? cuenta.username : undefined;
  }

  private procesarPagoDirecto(pedidoId: number, monto: number): void {
    if (this.metodoPago === 'WEBPAY' && !this.webpayToken) {
      this.irAWebpay(pedidoId, monto);
      return;
    }
    this.procesando = true;

    const solicitud: SolicitudPago = {
      pedidoId,
      usuarioId: this.pedido?.usuarioId || 'usuario-demo',
      monto,
      metodoPago: this.metodoPago,
      simularRechazo: this.simularRechazo,
      numeroTarjeta: this.esTarjeta ? this.tarjeta.numero : undefined,
      titular: this.esTarjeta ? this.tarjeta.titular : undefined,
      vencimiento: this.esTarjeta ? this.tarjeta.vencimiento : undefined,
      cvv: this.esTarjeta ? this.tarjeta.cvv : undefined,
      tokenWebpay: this.webpayToken || undefined,
      emailCliente: this.correoCliente() || this.correoGuardado
    };
    this.webpayToken = null;

    this.pagoService.procesarPago(solicitud).subscribe({
      next: (res) => {
        this.procesando = false;
        if (res.estado === 'APROBADO') {
          this.resultado = 'aprobado';
          this.toastService.exito(`¡Pago aprobado directamente en ms-pagos! Pedido #${pedidoId} confirmado.`);
        } else if (res.estado === 'BLOQUEADO_POR_FRAUDE') {
          this.resultado = 'fraude';
          this.errorPago = res.motivo || 'Transacción bloqueada preventivamente por el motor Antifraude.';
          this.toastService.error(this.errorPago);
        } else {
          this.resultado = 'rechazado';
          this.toastService.error(`Pago rechazado por el banco para pedido #${pedidoId}.`);
          this.carritoService.obtenerCarrito().subscribe({ next: (c) => (this.carrito = c), error: () => {} });
        }
      },
      error: (err) => {
        this.procesando = false;
        if (err.status === 422 || err.error?.error === 'FRAUDE_DETECTADO') {
          this.resultado = 'fraude';
          const mensaje = err.error?.mensaje || 'Transacción bloqueada por seguridad: más de 3 intentos en 10 segundos.';
          this.errorPago = mensaje;
          this.toastService.error(mensaje);
        } else {
          this.resultado = 'fallo';
          this.errorPago = mensajeDeError(err, 'Fallo de comunicación directa con ms-pagos.');
          this.toastService.error(this.errorPago);
        }
      }
    });
  }

  probarAtaqueAntifraude(): void {
    this.toastService.info('Disparando 4 solicitudes simultáneas para probar regla antifraude...');
    const tarjetaPrueba = '4111 2222 3333 4444';
    this.tarjeta.numero = tarjetaPrueba;

    for (let i = 1; i <= 4; i++) {
      setTimeout(() => {
        this.pagoService.procesarPago({
          pedidoId: Date.now() + i,
          usuarioId: 'tester-fraude',
          monto: 50000,
          metodoPago: 'TARJETA_CREDITO',
          numeroTarjeta: tarjetaPrueba,
          titular: 'Ataque Simulado',
          vencimiento: '12/28',
          cvv: '999'
        }).subscribe({
          next: () => {
            this.toastService.info(`Intento #${i} recibido.`);
          },
          error: (err) => {
            if (err.status === 422 || err.error?.error === 'FRAUDE_DETECTADO') {
              this.resultado = 'fraude';
              this.errorPago = `¡REGLA ANTIFRAUDE ACTIVADA EN INTENTO #${i}!: ${err.error?.mensaje}`;
              this.toastService.error(this.errorPago);
            }
          }
        });
      }, i * 300);
    }
  }

  reiniciar(): void {
    this.resultado = null;
    this.errorPago = null;
    this.pedido = null;
    this.metodoPago = 'TARJETA_CREDITO';
    this.simularRechazo = false;
    this.webpayToken = null;
    this.ngOnInit();
  }
}
