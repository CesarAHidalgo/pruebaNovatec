import { Component, inject, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { ApiService, errorMessage } from './api.service';
import { OpeningApplication, Page, money, statusLabel } from './models';

@Component({
  selector: 'app-applications', standalone: true, imports: [ReactiveFormsModule],
  template: `
    <section class="page-heading"><div><p class="eyebrow">CADA PASO CUENTA</p><h1>Tus solicitudes, en un solo lugar.</h1><p>Consulta el estado de tus productos con tu número de documento.</p></div></section>
    <section class="surface">
      <form class="lookup-form" [formGroup]="form" (ngSubmit)="search(0)"><label>Número de documento<input formControlName="document" placeholder="Ej. 100000001" maxlength="30"></label><button class="button" type="submit" [disabled]="loading()">{{loading() ? 'Consultando…' : 'Consultar solicitudes'}}</button></form>
      @if (form.invalid && form.touched) {<p class="field-error">Usa entre 3 y 30 letras, números o guiones.</p>}
      @if (error()) {<div class="notice error" role="alert">{{error()}}</div>}
      @if (message()) {<div class="notice success" role="status">{{message()}}</div>}
      @if (result(); as result) {
        <div class="section-title"><h2>Historial de solicitudes</h2><span class="count">{{result.totalElements}} registros</span><button class="text-button" type="button" (click)="search(result.number)" [disabled]="loading()">Actualizar</button></div>
        @if (result.content.length) {
          <div class="table-scroll"><table><thead><tr><th>Producto / solicitud</th><th>Monto inicial</th><th>Fecha</th><th>Estado</th><th>Acción de asesor</th></tr></thead><tbody>
            @for (item of result.content; track item.id) {
              <tr><td><strong>{{item.productCode}}</strong><small class="mono">{{item.id}}</small></td><td>{{money(item.initialAmount, item.currency)}} <small>{{item.currency}}</small></td><td>{{date(item.createdAt)}}</td><td><span class="badge" [class.pending]="item.status === 'PENDING'" [class.approved]="item.status === 'APPROVED'" [class.rejected]="item.status === 'REJECTED'">{{label(item.status)}}</span>@if (item.rejectionReason) {<small class="rejection-reason">{{item.rejectionReason}}</small>}</td><td>@if (item.status === 'PENDING') {<button class="button secondary compact" type="button" [disabled]="busyId() !== ''" (click)="approve(item)">{{busyId() === item.id ? 'Aprobando…' : 'Aprobar'}}</button>} @else {<span class="muted">—</span>}</td></tr>
            }
          </tbody></table></div>
          <div class="pagination"><span>Página {{result.number + 1}} de {{result.totalPages}}</span><div><button type="button" class="button secondary compact" (click)="search(result.number - 1)" [disabled]="result.number === 0 || loading()">Anterior</button><button type="button" class="button secondary compact" (click)="search(result.number + 1)" [disabled]="result.number + 1 >= result.totalPages || loading()">Siguiente</button></div></div>
        } @else {<div class="empty"><span aria-hidden="true">≡</span><h3>Aún no hay solicitudes</h3><p>Cuando registres una solicitud con este documento, aparecerá aquí.</p></div>}
      } @else if (!loading() && !error()) {<div class="empty"><span aria-hidden="true">◎</span><h3>Conoce cómo van tus planes</h3><p>Ingresa tu documento para consultar el historial.</p></div>}
    </section>
    <p class="demo-note">Modo de demostración: la acción de aprobación está disponible sin autenticación. Los estados se actualizan al consultar o pulsar Actualizar.</p>
  `
})
export class ApplicationsComponent {
  private api = inject(ApiService); private fb = inject(FormBuilder);
  form = this.fb.nonNullable.group({document: ['', [Validators.required, Validators.pattern('[A-Za-z0-9-]{3,30}')]]});
  result = signal<Page<OpeningApplication> | null>(null); error = signal(''); message = signal('');
  loading = signal(false); busyId = signal(''); money = money; label = statusLabel;
  date = (value: string) => new Intl.DateTimeFormat('es-CO', {dateStyle: 'medium', timeStyle: 'short'}).format(new Date(value));
  async search(page: number, keepMessage = false) {
    this.form.markAllAsTouched(); if (this.form.invalid) return;
    this.loading.set(true); this.error.set(''); if (!keepMessage) this.message.set('');
    try { this.result.set(await this.api.applications(this.form.getRawValue().document, page)); }
    catch (e) { this.result.set(null); this.error.set(errorMessage(e)); }
    finally { this.loading.set(false); }
  }
  async approve(item: OpeningApplication) {
    this.busyId.set(item.id); this.error.set(''); this.message.set('');
    try { await this.api.approve(item.id); this.message.set('Solicitud aprobada correctamente.'); await this.search(this.result()?.number ?? 0, true); }
    catch (e) { this.error.set(errorMessage(e)); }
    finally { this.busyId.set(''); }
  }
}
