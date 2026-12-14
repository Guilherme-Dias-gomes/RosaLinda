import { HttpContextToken } from '@angular/common/http';

/** Quando verdadeiro, o interceptor nao exibe mensagem de erro (a tela trata). */
export const SILENT_ERRORS = new HttpContextToken<boolean>(() => false);
