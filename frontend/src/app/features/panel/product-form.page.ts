import { ChangeDetectionStrategy, Component, OnInit, computed, inject, input, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { Router, RouterLink } from '@angular/router';
import { AuditApi, ProductApi } from '../../core/api';
import { AuditEvent } from '../../core/models';
import { toApiError } from '../../core/http-error';
import { ToastService } from '../../core/toast.service';
import { FieldError } from '../../shared/field-error';
import { applyServerErrors, decimals2, integer, notBlank, touchAll } from '../../shared/forms';
import { Icon } from '../../shared/icon';
import { FechaPipe } from '../../shared/pipes';
import { ErrorState } from '../../shared/states';

@Component({
  selector: 'app-product-form-page',
  imports: [ReactiveFormsModule, RouterLink, FieldError, Icon, ErrorState, FechaPipe],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <div class="page narrow">
      <a class="back" routerLink="/panel/productos"><app-icon name="arrow-left" />Productos</a>
      <header class="page-header">
        <div>
          <span class="eyebrow">{{ isEdit() ? 'Editar · ID ' + id() : 'Inventario' }}</span>
          <h1>{{ isEdit() ? 'Editar producto' : 'Nuevo producto' }}</h1>
          <p>{{ isEdit() ? 'Los cambios se aplican de inmediato en el catálogo y en caja.' : 'Completa los datos para publicarlo en el catálogo.' }}</p>
        </div>
      </header>

      @if (loadError()) {
        <div class="card"><app-error-state [message]="loadError()!">
          <a class="btn btn-sm" routerLink="/panel/productos">Volver</a>
        </app-error-state></div>
      } @else {
        <form class="card" [formGroup]="form" (ngSubmit)="submit()" novalidate [attr.aria-busy]="loading()">
          <div class="card-body">
            @if (loading()) {
              <div class="form-grid">
                @for (i of [1,2,3,4]; track i) { <div class="stack-sm"><span class="skeleton" style="width: 30%; height: 10px"></span><span class="skeleton" style="height: 38px"></span></div> }
              </div>
            } @else {
              <div class="form-grid">
                <p class="form-legend"><span class="req" aria-hidden="true">*</span> Campos obligatorios</p>
                <div class="field span-2">
                  <label for="name">Nombre <span class="req" aria-hidden="true">*</span></label>
                  <input id="name" aria-required="true" class="input" formControlName="name" maxlength="80" placeholder="Ej. Leche entera 1 L" />
                  <app-field-error [control]="form.controls.name" label="El nombre" />
                </div>
                <div class="field span-2">
                  <label for="category">Categoría <span class="req" aria-hidden="true">*</span></label>
                  <input id="category" aria-required="true" class="input" formControlName="category" list="categorias" maxlength="40" placeholder="Ej. Lácteos" />
                  <datalist id="categorias">
                    @for (cat of suggestions; track cat) { <option [value]="cat"></option> }
                  </datalist>
                  <app-field-error [control]="form.controls.category" label="La categoría" />
                </div>
                <div class="field">
                  <label for="price">Precio <span class="req" aria-hidden="true">*</span></label>
                  <div class="input-prefix">
                    <span>S/</span>
                    <input id="price" aria-required="true" class="input num" type="number" inputmode="decimal" step="0.10" min="0.10" formControlName="price" placeholder="0.00" />
                  </div>
                  <app-field-error [control]="form.controls.price" label="El precio" />
                </div>
                <div class="field">
                  <label for="stock">{{ isEdit() ? 'Stock' : 'Stock inicial' }} <span class="req" aria-hidden="true">*</span></label>
                  <input id="stock" aria-required="true" class="input num" type="number" inputmode="numeric" step="1" min="0" formControlName="stock" placeholder="0" />
                  <span class="hint">Unidades disponibles para la venta.</span>
                  <app-field-error [control]="form.controls.stock" label="El stock" />
                </div>
              </div>
              @if (error()) {
                <div class="alert alert-danger form-alert" role="alert"><app-icon name="alert-circle" [size]="18" />
                  <div><strong>No se pudo guardar</strong>{{ error() }}</div></div>
              }
            }
          </div>
          <div class="card-footer">
            <span>{{ form.dirty ? 'Hay cambios sin guardar' : '' }}</span>
            <div class="row">
              <a class="btn" routerLink="/panel/productos">Cancelar</a>
              <button class="btn btn-primary" type="submit" [disabled]="saving() || loading()">
                @if (saving()) { <span class="spinner"></span> Guardando… } @else { {{ isEdit() ? 'Guardar cambios' : 'Crear producto' }} }
              </button>
            </div>
          </div>
        </form>

        @if (isEdit()) {
          <section class="card history">
            <header class="card-header"><div><h2>Historial del producto</h2><p>Cambios de precio, reposiciones y ediciones.</p></div></header>
            @if (historyLoading()) {
              <div class="card-body stack-sm">@for (i of [1,2,3]; track i) { <span class="skeleton" style="height: 14px"></span> }</div>
            } @else if (history().length === 0) {
              <p class="card-body muted">Sin cambios registrados todavía.</p>
            } @else {
              <ol class="timeline card-body">
                @for (h of history(); track h.id) {
                  <li>
                    <span class="dot"></span>
                    <div>
                      <div class="row wrap">
                        <strong>{{ h.actionLabel }}</strong>
                        @if (h.oldValue || h.newValue) {
                          <span class="diff">
                            @if (h.oldValue) { <span class="old">{{ h.oldValue }}</span><app-icon name="arrow-right" [size]="12" /> }
                            <span class="new">{{ h.newValue }}</span>
                          </span>
                        }
                      </div>
                      <span class="muted meta">{{ h.actorUsername ?? 'Sistema' }} · {{ h.occurredAt | fecha }}@if (h.details) { · {{ h.details }} }</span>
                    </div>
                  </li>
                }
              </ol>
            }
          </section>
        }
      }
    </div>
  `,
  styles: `
    .narrow { max-width: 760px; }
    .back { display: inline-flex; align-items: center; gap: 6px; margin-bottom: var(--s-4); color: var(--ink-3); font-size: var(--text-sm); font-weight: 500; }
    .back:hover { color: var(--ink); text-decoration: none; }
    .form-alert { margin-top: var(--s-5); }
    .history { margin-top: var(--s-6); }
    .timeline { list-style: none; margin: 0; display: grid; gap: var(--s-4); }
    .timeline li { position: relative; display: grid; grid-template-columns: 12px 1fr; gap: var(--s-3); font-size: var(--text-sm); }
    .timeline li:not(:last-child)::after { content: ''; position: absolute; left: 5px; top: 16px; bottom: calc(-1 * var(--s-4)); width: 1px; background: var(--line); }
    .dot { width: 11px; height: 11px; margin-top: 4px; border-radius: 50%; border: 2px solid var(--brand); background: var(--surface); }
    .diff { display: inline-flex; align-items: center; gap: 6px; font-variant-numeric: tabular-nums; }
    .old { color: var(--ink-3); text-decoration: line-through; }
    .new { font-weight: 600; }
    .meta { font-size: var(--text-xs); }
    @media (max-width: 640px) { .card-footer { flex-direction: column-reverse; align-items: stretch; } .card-footer .row > * { flex: 1; } }
  `,
})
export class ProductFormPage implements OnInit {
  private readonly fb = inject(FormBuilder);
  private readonly api = inject(ProductApi);
  private readonly audit = inject(AuditApi);
  private readonly router = inject(Router);
  private readonly toast = inject(ToastService);

  /** Viene del parámetro de ruta :id (withComponentInputBinding). */
  readonly id = input<string>();
  protected readonly isEdit = computed(() => !!this.id());
  protected readonly loading = signal(false);
  protected readonly saving = signal(false);
  protected readonly error = signal<string | null>(null);
  protected readonly loadError = signal<string | null>(null);
  protected readonly history = signal<AuditEvent[]>([]);
  protected readonly historyLoading = signal(false);
  protected readonly suggestions = ['Abarrotes', 'Bebidas', 'Lacteos', 'Limpieza', 'Panaderia', 'Snacks'];

  protected readonly form = this.fb.group({
    name: this.fb.nonNullable.control('', [Validators.required, notBlank, Validators.minLength(2), Validators.maxLength(80)]),
    category: this.fb.nonNullable.control('', [Validators.required, notBlank, Validators.maxLength(40)]),
    price: this.fb.control<number | null>(null, [Validators.required, Validators.min(0.1), Validators.max(99999.99), decimals2]),
    stock: this.fb.control<number | null>(null, [Validators.required, Validators.min(0), Validators.max(100000), integer]),
  });

  ngOnInit(): void {
    const id = this.id();
    if (!id) return;
    this.loading.set(true);
    this.api.get(Number(id)).subscribe({
      next: (product) => {
        this.form.reset({ name: product.name, category: product.category, price: Number(product.price), stock: product.stock });
        this.loading.set(false);
      },
      error: (err) => {
        this.loadError.set(toApiError(err).message);
        this.loading.set(false);
      },
    });
    this.loadHistory(Number(id));
  }

  private loadHistory(id: number): void {
    this.historyLoading.set(true);
    this.audit.productHistory(id).subscribe({
      next: (events) => {
        this.history.set(events);
        this.historyLoading.set(false);
      },
      error: () => this.historyLoading.set(false),
    });
  }

  submit(): void {
    this.error.set(null);
    touchAll(this.form);
    if (this.form.invalid) return;
    this.saving.set(true);
    const value = this.form.getRawValue();
    const body = { name: value.name.trim(), category: value.category.trim(), price: Number(value.price), stock: Number(value.stock) };
    const request = this.isEdit() ? this.api.update(Number(this.id()), body) : this.api.create(body);
    request.subscribe({
      next: (product) => {
        this.saving.set(false);
        this.form.markAsPristine();
        this.toast.ok(this.isEdit() ? 'Producto actualizado' : 'Producto creado', product.name);
        void this.router.navigate(['/panel/productos']);
      },
      error: (err) => {
        this.saving.set(false);
        const apiError = toApiError(err);
        applyServerErrors(this.form, apiError);
        this.error.set(apiError.message);
      },
    });
  }
}
