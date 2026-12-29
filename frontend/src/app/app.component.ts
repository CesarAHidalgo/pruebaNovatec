import { Component, signal } from '@angular/core';
import { CatalogComponent } from './catalog.component';
import { ApplicationsComponent } from './applications.component';
import { ManagementComponent } from './management.component';

@Component({
  selector: 'app-root', standalone: true,
  imports: [CatalogComponent, ApplicationsComponent, ManagementComponent],
  template: `
    <a class="skip-link" href="#main">Saltar al contenido</a>
    <aside class="sidebar">
      <a class="brand" href="/" aria-label="Nova, inicio"><span class="brand-mark">n</span><span>nova<span class="brand-dot">.</span></span></a>
      <p class="nav-caption">TU ESPACIO FINANCIERO</p>
      <nav aria-label="Navegación principal">
        <button type="button" [class.active]="view() === 'catalog'" [attr.aria-current]="view() === 'catalog' ? 'page' : null" (click)="view.set('catalog')"><span aria-hidden="true">▦</span> Catálogo</button>
        <button type="button" [class.active]="view() === 'applications'" [attr.aria-current]="view() === 'applications' ? 'page' : null" (click)="view.set('applications')"><span aria-hidden="true">≡</span> Mis solicitudes</button>
        <button type="button" [class.active]="view() === 'management'" [attr.aria-current]="view() === 'management' ? 'page' : null" (click)="view.set('management')"><span aria-hidden="true">◇</span> Gestión de productos</button>
      </nav>
      <div class="sidebar-note"><span class="small-orbit" aria-hidden="true">↗</span><strong>Un paso hacia tus metas.</strong><p>Explora, elige y da seguimiento a tus solicitudes.</p></div>
      <div class="sidebar-bottom"><span class="status-dot"></span> Entorno de demostración</div>
    </aside>
    <div class="workspace">
      <header class="topbar"><span>Personas <span class="breadcrumb">/ {{view() === 'catalog' ? 'Productos financieros' : view() === 'applications' ? 'Solicitudes' : 'Gestión'}}</span></span><div class="demo-profile"><span class="avatar">N</span><span>Experiencia Nova<small>Demo · sin autenticación</small></span></div></header>
      <main id="main">
        @switch (view()) {
          @case ('catalog') { <app-catalog /> }
          @case ('applications') { <app-applications /> }
          @case ('management') { <app-management /> }
        }
      </main>
      <footer>Nova · Demostración de productos financieros <span>Prueba técnica Novatec</span></footer>
    </div>
  `
})
export class AppComponent { view = signal<'catalog' | 'applications' | 'management'>('catalog'); }
