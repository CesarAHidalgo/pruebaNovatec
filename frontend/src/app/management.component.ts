import { Component, OnInit, inject, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { ApiService, errorMessage } from './api.service';
import { Currency, Page, Product, ProductInput, ProductType, TYPES, money, typeLabel } from './models';

@Component({
  selector: 'app-management', standalone: true, imports: [ReactiveFormsModule],
  template: `
    <section class="page-heading"><div><p class="eyebrow">GESTIÓN COMERCIAL</p><h1>Un catálogo que evoluciona.</h1><p>Registra productos, actualiza sus condiciones y administra su disponibilidad.</p></div><button type="button" class="button" (click)="newProduct()">+ Nuevo producto</button></section>
    @if (error()) {<div class="notice error" role="alert">{{error()}}</div>}
    @if (message()) {<div class="notice success" role="status">{{message()}}</div>}
    @if (editing()) {
      <section class="surface edit-panel"><div class="section-title"><h2>{{existing() ? 'Editar producto' : 'Registrar producto'}}</h2><button class="text-button" type="button" (click)="editing.set(false)">Cerrar</button></div>
        <form [formGroup]="form" (ngSubmit)="save()">
          <div class="form-grid"><label>Código<input formControlName="code" [readonly]="existing()" placeholder="AHORRO_COP" maxlength="40"></label><label>Nombre<input formControlName="name" placeholder="Nombre del producto" maxlength="120"></label><label>Tipo<select formControlName="type">@for (type of types; track type.value) {<option [value]="type.value">{{type.label}}</option>}</select></label><label>Moneda<select formControlName="currency"><option value="COP">COP · Peso colombiano</option><option value="USD">USD · Dólar estadounidense</option></select></label><label>Tasa anual (%)<input formControlName="annualRate" inputmode="decimal" placeholder="5.25"></label><label>Monto mínimo<input formControlName="minimumAmount" inputmode="decimal" placeholder="100000"></label><label class="wide-field">Descripción<textarea formControlName="description" rows="3" maxlength="1000" placeholder="Describe las condiciones del producto"></textarea></label></div>
          @if (form.invalid && form.touched) {<p class="field-error">Completa todos los campos. Código: mayúsculas, números, guion o guion bajo. Tasa: 0 a 100 con hasta 4 decimales. Monto: no negativo con hasta 2 decimales.</p>}
          <div class="form-actions"><small>USD está disponible solo para cuentas de ahorros y CDT.</small><button type="submit" class="button" [disabled]="saving()">{{saving() ? 'Guardando…' : 'Guardar producto'}}</button></div>
        </form>
      </section>
    }
    <section class="surface"><div class="section-title"><h2>Productos registrados</h2><div class="segmented" aria-label="Estado de productos"><button type="button" [class.chosen]="status() === 'ACTIVE'" [disabled]="loading() || saving()" (click)="changeFilter('ACTIVE')">Activos</button><button type="button" [class.chosen]="status() === 'INACTIVE'" [disabled]="loading() || saving()" (click)="changeFilter('INACTIVE')">Inactivos</button></div><button type="button" class="text-button" [disabled]="saving()" (click)="seed()">Cargar demo</button></div>
      @if (loading()) {<div class="loading" role="status"><span class="spinner"></span> Consultando catálogo…</div>}
      @else if (products()?.content?.length) {
        <div class="table-scroll"><table><thead><tr><th>Producto</th><th>Tipo</th><th>Monto mínimo</th><th>Estado</th><th>Acciones</th></tr></thead><tbody>@for (product of products()!.content; track product.code) {<tr><td><strong>{{product.name}}</strong><small class="mono">{{product.code}}</small></td><td>{{label(product.type)}}</td><td>{{money(product.minimumAmount, product.currency)}} <small>{{product.currency}}</small></td><td><span class="badge" [class.approved]="product.status === 'ACTIVE'">{{product.status === 'ACTIVE' ? 'Activo' : 'Inactivo'}}</span></td><td><div class="row-actions"><button type="button" class="text-button" [disabled]="product.status === 'INACTIVE' || saving()" (click)="edit(product)">Editar</button><button type="button" class="text-button" [class.danger]="product.status === 'ACTIVE'" [disabled]="saving()" (click)="toggle(product)">{{product.status === 'ACTIVE' ? 'Desactivar' : 'Reactivar'}}</button></div></td></tr>}</tbody></table></div>
        <div class="pagination"><span>Página {{products()!.number + 1}} de {{products()!.totalPages}}</span><div><button type="button" class="button secondary compact" [disabled]="products()!.number === 0" (click)="load(products()!.number - 1)">Anterior</button><button type="button" class="button secondary compact" [disabled]="products()!.number + 1 >= products()!.totalPages" (click)="load(products()!.number + 1)">Siguiente</button></div></div>
      } @else {<div class="empty"><span aria-hidden="true">◇</span><h3>No hay productos {{status() === 'ACTIVE' ? 'activos' : 'inactivos'}}</h3><p>Registra un producto nuevo o carga los ejemplos de demostración.</p></div>}
    </section>
    <p class="demo-note">Entorno de demostración sin autenticación. Desactivar un producto rechaza sus solicitudes pendientes mediante un evento.</p>
  `
})
export class ManagementComponent implements OnInit {
  private api = inject(ApiService); private fb = inject(FormBuilder);
  types = TYPES; money = money; label = typeLabel;
  products = signal<Page<Product> | null>(null); status = signal<'ACTIVE' | 'INACTIVE'>('ACTIVE');
  loading = signal(false); saving = signal(false); editing = signal(false); existing = signal(false);
  error = signal(''); message = signal('');
  form = this.fb.nonNullable.group({
    code: ['', [Validators.required, Validators.pattern('[A-Z0-9_-]{1,40}')]],
    name: ['', [Validators.required, Validators.maxLength(120), Validators.pattern('.*\\S.*')]],
    type: ['SAVINGS_ACCOUNT' as ProductType, Validators.required],
    description: ['', [Validators.required, Validators.maxLength(1000), Validators.pattern('[\\s\\S]*\\S[\\s\\S]*')]],
    annualRate: ['0', [Validators.required, Validators.min(0), Validators.max(100), Validators.pattern('\\d{1,3}(\\.\\d{1,4})?')]],
    minimumAmount: ['0', [Validators.required, Validators.pattern('\\d{1,16}(\\.\\d{1,2})?')]],
    currency: ['COP' as Currency, Validators.required]
  });
  ngOnInit() { void this.load(0); }
  async load(page: number) {
    this.loading.set(true);
    try { this.products.set(await this.api.products({status: this.status(), page, size: 10})); }
    catch (e) { this.products.set(null); this.error.set(errorMessage(e)); }
    finally { this.loading.set(false); }
  }
  changeFilter(status: 'ACTIVE' | 'INACTIVE') { this.status.set(status); this.error.set(''); void this.load(0); }
  newProduct() { this.form.reset(); this.existing.set(false); this.editing.set(true); this.error.set(''); this.message.set(''); }
  edit(product: Product) {
    this.form.reset({...product, annualRate: String(product.annualRate), minimumAmount: String(product.minimumAmount)});
    this.existing.set(true); this.editing.set(true); this.error.set(''); this.message.set('');
    window.scrollTo({top: 0, behavior: 'smooth'});
  }
  async save() {
    this.form.markAllAsTouched(); if (this.form.invalid || this.saving()) return;
    this.saving.set(true); this.error.set(''); this.message.set('');
    const input: ProductInput = {...this.form.getRawValue(), status: 'ACTIVE'};
    try {
      if (this.existing()) await this.api.updateProduct(input); else await this.api.createProduct(input);
      this.message.set('Producto guardado correctamente.'); this.editing.set(false); this.status.set('ACTIVE'); await this.load(0);
    } catch (e) { this.error.set(errorMessage(e)); }
    finally { this.saving.set(false); }
  }
  async toggle(product: Product) {
    if (product.status === 'ACTIVE' && !window.confirm('Desactivar ' + product.name + ' rechazará sus solicitudes pendientes. ¿Continuar?')) return;
    this.saving.set(true); this.error.set(''); this.message.set('');
    try {
      await this.api.changeStatus(product);
      this.message.set(product.status === 'ACTIVE' ? 'Producto desactivado. Sus solicitudes pendientes se actualizarán en unos momentos.' : 'Producto reactivado.');
      await this.load(0);
    } catch (e) { this.error.set(errorMessage(e)); }
    finally { this.saving.set(false); }
  }
  async seed() {
    this.saving.set(true); this.error.set('');
    try { await this.api.loadDemo(); this.message.set('Catálogo de demostración cargado.'); this.status.set('ACTIVE'); await this.load(0); }
    catch (e) { this.error.set(errorMessage(e)); }
    finally { this.saving.set(false); }
  }
}
