import { HttpErrorResponse, HttpInterceptorFn } from '@angular/common/http';
import { inject } from '@angular/core';
import { catchError, throwError } from 'rxjs';

import { Auth } from './auth';
import { SILENT_ERRORS } from './http-context';
import { Notify } from '../shared/notify';

/** Tratamento padronizado de erros HTTP: mensagens amigaveis e redirecionamento em sessao expirada. */
export const errorInterceptor: HttpInterceptorFn = (req, next) => {
  const auth = inject(Auth);
  const notify = inject(Notify);
  return next(req).pipe(
    catchError((err: HttpErrorResponse) => {
      const silent = req.context.get(SILENT_ERRORS);
      if (err.status === 401 && !req.url.includes('/auth/')) {
        if (auth.loggedIn()) {
          notify.error('Sua sessão expirou. Faça login novamente.');
        }
        auth.clear();
      } else if (!silent) {
        notify.error(errorMessage(err));
      }
      return throwError(() => err);
    }),
  );
};

export function errorMessage(err: unknown): string {
  if (err instanceof HttpErrorResponse) {
    if (err.status === 0) {
      return 'Não foi possível contatar o servidor. Verifique a conexão; se o sistema estava parado, aguarde até 1 minuto e tente de novo.';
    }
    const body = err.error;
    if (body && typeof body === 'object' && 'message' in body) {
      const fields = (body as { fields?: { field: string; message: string }[] }).fields;
      const detail = fields?.length ? ': ' + fields.map((f) => `${f.field} (${f.message})`).join(', ') : '';
      return String((body as { message: string }).message) + detail;
    }
    if (err.status === 403) {
      return 'Você não tem permissão para esta operação.';
    }
    if (err.status >= 500) {
      return 'Erro no servidor. Tente novamente em instantes.';
    }
  }
  return 'Ocorreu um erro inesperado.';
}
