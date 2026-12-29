import { Component, OnInit, inject, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { ApiService, errorMessage } from './api.service';
import { Currency, OpeningApplication, Page, Product, TYPES, money, rate, typeLabel, typeShort } from './models';

@Component({
  selector: 'app-catalog', standalone: true, imports: [ReactiveFormsModule],
  template: `
    <section class="page-heading"><div><p class="eyebrow">ELIGE TU SIGUIENTE PASO</p><h1>Más posibilidades para tus planes.</h1><p>Encuentra el producto que va contigo y solicita su apertura en pocos pasos.</p></div><div class="heading-emblem" aria-hidden="true">↗</div></section>
    <div class="catalog-layout">
      <section aria-labelledby="catalog-title">
        <div class="section-title"><h2 id="catalog-title">Explora el catálogo</h2><span class="count">{{products()?.totalElements ?? 0}} productos</span></div>
        <form class="filters" [formGroup]="filters" (ngSubmit)="load(0)">
          <label>Tipo de producto<select formControlName="type"><option value="">Todos los productos</option>@for (type of types; track type.value) {<option [value]="type.value">{{type.label}}</option>}</select></label>
          <label>Tasa desde (%)<input formControlName="minRate" type="number" min="0" max="100" step="0.0001" placeholder="0"></label>
          <label>Tasa hasta (%)<input formControlName="maxRate" type="number" min="0" max="100" step="0.0001" placeholder="100"></label>
          <button class="button secondary" type="submit" [disabled]="loading()">Filtrar</button>
        </form>
        @if (error()) {<div class="notice error" role="alert">{{error()}} <button type="button" class="text-button" (click)="load(0)">Reintentar</button></div>}
        @if (loading()) {<div class="loading" role="status"><span class="spinner"></span> Consultando productos…</div>}
        @else if (products()?.content?.length) {
          <div class="product-grid">
            @for (product of products()!.content; track product.code) {
              <article class="product-card" [class.selected]="selected()?.code === product.code">
                <div class="card-top"><span class="product-icon" [class.credit]="product.type === 'CREDIT_CARD' || product.type === 'CONSUMER_LOAN'">{{short(product.type)}}</span><span class="product-kind">{{label(product.type)}}</span></div>
                <h3>{{product.name}}</h3><p class="product-description">{{product.description}}</p>
                <div class="rate-line"><strong>{{rate(product.annualRate)}}<span>%</span></strong><span>Tasa de interés<br>anual</span></div>
                <div class="card-divider"></div><div class="minimum"><span>Monto mínimo de apertura</span><strong>{{money(product.minimumAmount, product.currency)}} <small>{{product.currency}}</small></strong></div>
                <button type="button" class="button card-button" [disabled]="submitting()" (click)="select(product)" [attr.aria-label]="'Solicitar ' + product.name">Solicitar producto <span aria-hidden="true">↗</span></button>
                <span class="product-code">{{product.code}}</span>
              </article>
            }
          </div>
          <div class="pagination"><span>Página {{products()!.number + 1}} de {{products()!.totalPages}}</span><div><button type="button" class="button secondary compact" (click)="load(products()!.number - 1)" [disabled]="products()!.number === 0">Anterior</button><button type="button" class="button secondary compact" (click)="load(products()!.number + 1)" [disabled]="products()!.number + 1 >= products()!.totalPages">Siguiente</button></div></div>
        } @else if (!error()) {
          <div class="empty"><span aria-hidden="true">◇</span><h3>No encontramos productos</h3><p>Prueba con otros filtros o carga el catálogo de demostración.</p><button type="button" class="button" [disabled]="seeding()" (click)="seed()">{{seeding() ? 'Cargando…' : 'Cargar catálogo de demostración'}}</button></div>
        }
      </section>
      <aside class="application-panel" aria-labelledby="application-title">
        <span class="step-label">TU PRÓXIMO PASO</span><h2 id="application-title">Solicita tu producto</h2>
        @if (!selected()) {
          <div class="selection-placeholder"><span class="outline-icon" aria-hidden="true">↖</span><h3>Todo empieza con una elección</h3><p>Selecciona un producto del catálogo para conocer sus condiciones y continuar.</p></div>
          <ol class="steps"><li><span>1</span>Elige tu producto</li><li><span>2</span>Completa tus datos</li><li><span>3</span>Consulta el resultado</li></ol>
        } @else {
          <div class="selected-summary"><span>{{label(selected()!.type)}}</span><h3>{{selected()!.name}}</h3><p>Desde {{money(selected()!.minimumAmount, selected()!.currency)}} {{selected()!.currency}}</p></div>
          @if (result()) {
            <div class="notice" [class.success]="result()!.status === 'PENDING'" [class.warning]="result()!.status === 'REJECTED'" role="status">
              <strong>{{result()!.status === 'PENDING' ? 'Solicitud registrada' : 'Solicitud rechazada'}}</strong>
              <p>{{result()!.status === 'PENDING' ? 'Quedó pendiente de aprobación. Puedes seguir su estado en Mis solicitudes.' : result()!.rejectionReason}}</p>
              <span class="request-id">Identificador: {{result()!.id}}</span>
            </div>
            <button type="button" class="button secondary full-width" (click)="result.set(null)">Nueva solicitud</button>
          } @else {
            <form [formGroup]="application" (ngSubmit)="submit()" class="stack-form">
              <label>Número de documento<input formControlName="customerDocument" [readonly]="submitting()" autocomplete="off" placeholder="Ej. 100000001" maxlength="30" [attr.aria-invalid]="application.controls.customerDocument.invalid && application.controls.customerDocument.touched"></label>
              @if (application.controls.customerDocument.invalid && application.controls.customerDocument.touched) {<small class="field-error">Usa entre 3 y 30 letras, números o guiones.</small>}
              <label>Monto inicial<input formControlName="initialAmount" [readonly]="submitting()" inputmode="decimal" placeholder="Ej. 100000" [attr.aria-invalid]="application.controls.initialAmount.invalid && application.controls.initialAmount.touched"></label>
              <small>Sin separadores de miles. Usa punto para los decimales.</small>
              @if (application.controls.initialAmount.invalid && application.controls.initialAmount.touched) {<small class="field-error">Ingresa un monto no negativo con máximo dos decimales.</small>}
              <label>Moneda<input [value]="selected()!.currency" readonly aria-readonly="true"></label>
              @if (submitError()) {<div class="notice error" role="alert">{{submitError()}}</div>}
              <button type="submit" class="button full-width" [disabled]="submitting()">{{submitting() ? 'Enviando solicitud…' : 'Enviar solicitud'}} <span aria-hidden="true">→</span></button>
              <p class="form-note">La apertura está sujeta a validación de condiciones y aprobación de un asesor.</p>
            </form>
          }
        }
      </aside>
    </div>
  `
})
export class CatalogComponent implements OnInit {
  private api = inject(ApiService); private fb = inject(FormBuilder);
  types = TYPES; money = money; rate = rate; label = typeLabel; short = typeShort;
  products = signal<Page<Product> | null>(null); loading = signal(false); error = signal('');
  selected = signal<Product | null>(null); result = signal<OpeningApplication | null>(null);
  submitting = signal(false); submitError = signal(''); seeding = signal(false);
  filters = this.fb.nonNullable.group({type: '', minRate: '', maxRate: ''});
  application = this.fb.nonNullable.group({
    customerDocument: ['', [Validators.required, Validators.pattern('[A-Za-z0-9-]{3,30}')]],
    initialAmount: ['', [Validators.required, Validators.pattern('\\d{1,16}(\\.\\d{1,2})?')]]
  });
  ngOnInit() { void this.load(0); }
  async load(page: number) {
    this.loading.set(true); this.error.set('');
    try { this.products.set(await this.api.products({...this.filters.getRawValue(), status: 'ACTIVE', page, size: 6})); }
    catch (e) { this.products.set(null); this.error.set(errorMessage(e)); }
    finally { this.loading.set(false); }
  }
  select(product: Product) {
    this.selected.set(product); this.result.set(null); this.submitError.set('');
    this.application.controls.initialAmount.setValue(String(product.minimumAmount));
    if (window.innerWidth < 1100) document.querySelector('.application-panel')?.scrollIntoView({behavior: 'smooth', block: 'start'});
  }
  async submit() {
    this.application.markAllAsTouched();
    const product = this.selected();
    if (!product || this.application.invalid || this.submitting()) return;
    this.submitting.set(true); this.submitError.set('');
    try { this.result.set(await this.api.apply({...this.application.getRawValue(), productCode: product.code, currency: product.currency as Currency})); }
    catch (e) { this.submitError.set(errorMessage(e)); }
    finally { this.submitting.set(false); }
  }
  async seed() {
    this.seeding.set(true); this.error.set('');
    try { await this.api.loadDemo(); this.filters.reset(); await this.load(0); }
    catch (e) { this.error.set(errorMessage(e)); }
    finally { this.seeding.set(false); }
  }
}
