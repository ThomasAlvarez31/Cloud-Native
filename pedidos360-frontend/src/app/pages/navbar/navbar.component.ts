import { Component, OnDestroy, OnInit } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule, NgForm } from '@angular/forms';
import { Router, RouterLink, RouterLinkActive } from '@angular/router';
import { Subject } from 'rxjs';
import { filter, takeUntil } from 'rxjs/operators';
import { MsalBroadcastService, MsalService } from '@azure/msal-angular';
import { EventMessage, EventType, InteractionStatus } from '@azure/msal-browser';
import { environment } from '../../../environments/environment';
import { CarritoService } from '../../services/carrito.service';
import { Toast, ToastService } from '../../services/toast.service';

@Component({
  selector: 'app-navbar',
  standalone: true,
  imports: [CommonModule, FormsModule, RouterLink, RouterLinkActive],
  templateUrl: './navbar.component.html'
})
export class NavbarComponent implements OnInit, OnDestroy {
  isAutenticado = false;
  nombreUsuario: string | null = null;
  cantidadCarrito = 0;
  terminoBusqueda = '';
  menuAbierto = false;
  campanaAbierta = false;
  notificaciones: Toast[] = [];

  private readonly destroy$ = new Subject<void>();

  constructor(
    private msalService: MsalService,
    private msalBroadcastService: MsalBroadcastService,
    private carritoService: CarritoService,
    public toastService: ToastService,
    private router: Router
  ) {}

  ngOnInit(): void {
    this.actualizarEstadoCuenta();

    this.carritoService.cantidadCarrito
      .pipe(takeUntil(this.destroy$))
      .subscribe((cantidad) => (this.cantidadCarrito = cantidad));

    this.toastService.notificaciones
      .pipe(takeUntil(this.destroy$))
      .subscribe((lista) => (this.notificaciones = lista));

    this.cargarCantidad();

    if (environment.authBypass) {
      return;
    }

    this.msalBroadcastService.msalSubject$
      .pipe(
        filter((msg: EventMessage) =>
          msg.eventType === EventType.LOGIN_SUCCESS || msg.eventType === EventType.LOGOUT_SUCCESS
        ),
        takeUntil(this.destroy$)
      )
      .subscribe(() => this.actualizarEstadoCuenta());

    this.msalBroadcastService.inProgress$
      .pipe(filter((s) => s === InteractionStatus.None), takeUntil(this.destroy$))
      .subscribe(() => this.actualizarEstadoCuenta());
  }

  buscar(formulario: NgForm): void {
    const termino = this.terminoBusqueda.trim();
    this.menuAbierto = false;
    this.router.navigate(['/catalogo'], { queryParams: termino ? { q: termino } : {} });
    formulario.resetForm();
    this.terminoBusqueda = '';
  }

  alternarCampana(): void {
    this.campanaAbierta = !this.campanaAbierta;
  }

  limpiarNotificaciones(): void {
    this.toastService.limpiarNotificaciones();
  }

  login(): void {
    if (environment.authBypass) {
      this.router.navigateByUrl('/login');
      return;
    }
    this.msalService.loginRedirect();
  }

  logout(): void {
    if (environment.authBypass) {
      this.router.navigateByUrl('/');
      return;
    }
    this.msalService.logoutRedirect();
  }

  cerrarSesionLocal(): void {
    this.menuAbierto = false;
    this.logout();
  }

  private cargarCantidad(): void {
    this.carritoService.obtenerCarrito().subscribe({ error: () => {} });
  }

  private actualizarEstadoCuenta(): void {
    if (environment.authBypass) {
      this.isAutenticado = true;
      this.nombreUsuario = 'Usuario Local';
      return;
    }
    const cuentas = this.msalService.instance.getAllAccounts();
    this.isAutenticado = cuentas.length > 0;
    this.nombreUsuario = cuentas[0]?.name ?? null;
  }

  ngOnDestroy(): void {
    this.destroy$.next();
    this.destroy$.complete();
  }
}
