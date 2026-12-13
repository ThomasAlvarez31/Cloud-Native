import { Component } from '@angular/core';
import { CommonModule } from '@angular/common';
import { Router, RouterLink } from '@angular/router';
import { MsalService } from '@azure/msal-angular';
import { environment } from '../../../environments/environment';

@Component({
  selector: 'app-login',
  standalone: true,
  imports: [CommonModule, RouterLink],
  templateUrl: './login.component.html'
})
export class LoginComponent {
  iniciando = false;
  error: string | null = null;

  constructor(private msalService: MsalService, private router: Router) {}

  get estaAutenticado(): boolean {
    if (environment.authBypass) {
      return true;
    }
    return this.msalService.instance.getAllAccounts().length > 0;
  }

  login(): void {
    if (this.iniciando) {
      return;
    }
    this.error = null;

    if (environment.authBypass) {
      this.router.navigateByUrl('/catalogo');
      return;
    }

    this.iniciando = true;
    try {
      this.msalService.loginRedirect({ scopes: ['User.Read'] });
    } catch (err: any) {
      this.iniciando = false;
      this.error = err?.message || 'No se pudo iniciar la sesión con Microsoft. Intenta nuevamente.';
    }
  }
}
