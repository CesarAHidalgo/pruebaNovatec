import { Injectable, inject } from '@angular/core';
import { HttpClient, HttpErrorResponse, HttpParams } from '@angular/common/http';
import { firstValueFrom } from 'rxjs';
import { ApplicationInput, OpeningApplication, Page, Product, ProductInput } from './models';

@Injectable({providedIn: 'root'})
export class ApiService {
  private http = inject(HttpClient);
  products(filters: Record<string, string | number> = {}) {
    let params = new HttpParams();
    for (const [key, value] of Object.entries(filters)) if (value !== '') params = params.set(key, value);
    return firstValueFrom(this.http.get<Page<Product>>('/api/products', {params}));
  }
  apply(input: ApplicationInput) { return firstValueFrom(this.http.post<OpeningApplication>('/api/applications', input)); }
  applications(document: string, page = 0) {
    return firstValueFrom(this.http.get<Page<OpeningApplication>>('/api/applications', {
      params: {customerDocument: document, page, size: 10}
    }));
  }
  approve(id: string) { return firstValueFrom(this.http.post<OpeningApplication>(`/api/applications/${encodeURIComponent(id)}/approve`, {})); }
  createProduct(input: ProductInput) { return firstValueFrom(this.http.post<Product>('/api/products', input)); }
  updateProduct(input: ProductInput) {
    return firstValueFrom(this.http.put<Product>(`/api/products/${encodeURIComponent(input.code)}`, input));
  }
  changeStatus(product: Product) {
    return firstValueFrom(this.http.patch<Product>(`/api/products/${encodeURIComponent(product.code)}/status`, {
      status: product.status === 'ACTIVE' ? 'INACTIVE' : 'ACTIVE'
    }));
  }
  async loadDemo() {
    const demo: ProductInput[] = [
      {code: 'NOVA_AHORRO', name: 'Ahorro a tu ritmo', type: 'SAVINGS_ACCOUNT', description: 'Un espacio para tus metas, con la flexibilidad de una cuenta de ahorros en pesos.', annualRate: '5.25', minimumAmount: '50000', currency: 'COP', status: 'ACTIVE'},
      {code: 'NOVA_CDT', name: 'Crece con un CDT', type: 'CDT', description: 'Dale un propósito a tu ahorro con una alternativa de inversión en pesos.', annualRate: '9.5', minimumAmount: '500000', currency: 'COP', status: 'ACTIVE'},
      {code: 'NOVA_USD', name: 'Ahorro en dólares', type: 'SAVINGS_ACCOUNT', description: 'Una opción para planear tus próximos objetivos en dólares estadounidenses.', annualRate: '2.75', minimumAmount: '100', currency: 'USD', status: 'ACTIVE'},
      {code: 'NOVA_CORRIENTE', name: 'Tu cuenta del día a día', type: 'CHECKING_ACCOUNT', description: 'Organiza tus movimientos con una cuenta corriente en pesos colombianos.', annualRate: '0', minimumAmount: '100000', currency: 'COP', status: 'ACTIVE'},
      {code: 'NOVA_TARJETA', name: 'Más posibilidades', type: 'CREDIT_CARD', description: 'Conoce esta alternativa de crédito y registra tu solicitud para evaluación.', annualRate: '24', minimumAmount: '0', currency: 'COP', status: 'ACTIVE'},
      {code: 'NOVA_CREDITO', name: 'Un impulso a tus planes', type: 'CONSUMER_LOAN', description: 'Una alternativa de financiación para ese proyecto que tienes en mente.', annualRate: '18.5', minimumAmount: '0', currency: 'COP', status: 'ACTIVE'}
    ];
    for (const product of demo) {
      try { await this.createProduct(product); }
      catch (error) { if (!(error instanceof HttpErrorResponse && error.status === 409)) throw error; }
    }
  }
}

export function errorMessage(error: unknown): string {
  if (error instanceof HttpErrorResponse) {
    const body = error.error;
    if (typeof body?.detail === 'string') {
      const fields = Array.isArray(body.errors) ? ' ' + body.errors.join(' · ') : '';
      return body.detail + fields;
    }
    if (error.status === 0 || error.status >= 500) return 'El servicio no está disponible en este momento. Intenta nuevamente en unos segundos.';
  }
  return 'No pudimos completar la operación. Intenta nuevamente.';
}
