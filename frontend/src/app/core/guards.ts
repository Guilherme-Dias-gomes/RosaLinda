import { inject } from '@angular/core';
import { CanActivateFn, Router } from '@angular/router';

import { Auth } from './auth';

export const authGuard: CanActivateFn = () => {
  const auth = inject(Auth);
  return auth.loggedIn() ? true : inject(Router).createUrlTree(['/login']);
};

/** Protecao de navegacao. A autorizacao real e sempre verificada no backend. */
export const adminGuard: CanActivateFn = () => {
  const auth = inject(Auth);
  if (!auth.loggedIn()) {
    return inject(Router).createUrlTree(['/login']);
  }
  return auth.isAdmin() ? true : inject(Router).createUrlTree(['/clientes']);
};

export const guestGuard: CanActivateFn = () => {
  const auth = inject(Auth);
  return auth.loggedIn() ? inject(Router).createUrlTree([auth.isAdmin() ? '/dashboard' : '/clientes']) : true;
};
