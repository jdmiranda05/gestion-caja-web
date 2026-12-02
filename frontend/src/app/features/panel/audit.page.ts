import { ChangeDetectionStrategy, Component, OnInit, computed, inject, input, signal } from '@angular/core';
import { AuditApi } from '../../core/api';
import { toApiError } from '../../core/http-error';
import { AuditCategory, AuditEvent, AuditFilter } from '../../core/models';
import { ToastService } from '../../core/toast.service';
import { downloadCsv, today } from '../../shared/csv';
import { Icon } from '../../shared/icon';
import { Pager } from '../../shared/pager';
import { FechaPipe } from '../../shared/pipes';
import { EmptyState, ErrorState, SkeletonRows } from '../../shared/states';

const PAGE_SIZE = 20;

export const CATEGORY_INFO: Record<AuditCategory, { label: string; tone: string }> = {
  SECURITY: { label: 'Seguridad', tone: 'danger' },
  USERS: { label: 'Usuarios', tone: 'info' },
  PRODUCTS: { label: 'Productos', tone: 'brand' },
  SALES: { label: 'Ventas', tone: 'ok' },
  CLAIMS: { label: 'Reclamos', tone: 'warn' },
};

const ROLE_LABEL: Record<string, string> = { CUSTOMER: 'Cliente', MANAGER: 'Gerente', ADMIN: 'Administrador' };

/** Historial de auditoría del sistema (solo ADMIN). */
@Component({
  selector: 'app-audit-page',
  imports: [Icon, Pager, EmptyState, ErrorState, SkeletonRows, FechaPipe],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <div class="page">
      <header class="page-header">
        <div>
          <span class="eyebrow">Solo administrador</span>
          <h1>Historial de cambios</h1>
          <p>Quién hizo qué y cuándo: accesos, roles, precios, stock, ventas y reclamos. Los registros no se pueden editar ni borrar.</p>
        </div>
        <div class="actions">
          <button class="btn" (click)="exportCsv()" [disabled]="exporting() || total() === 0">
            @if (exporting()) { <span class="spinner"></span> } @else { <app-icon name="receipt" /> } Exportar CSV
          </button>
        </div>
      </header>

      <section class="card">
        <div class="toolbar">
          <div class="input-group">
            <app-icon name="search" />
            <input class="input" type="search" placeholder="Usuario, registro o detalle…" aria-label="Buscar en el historial"
                   [value]="query()" (input)="onQuery($any($event.target).value)" />
          </div>
          <div class="dates">
            <label class="sr-only" for="from">Desde</label>
            <input id="from" class="input" type="date" [value]="from()" [max]="to() || todayIso"
                   (change)="setFrom($any($event.target).value)" title="Desde" />
            <span class="muted">a</span>
            <label class="sr-only" for="to">Hasta</label>
            <input id="to" class="input" type="date" [value]="to()" [min]="from()" [max]="todayIso"
                   (change)="setTo($any($event.target).value)" title="Hasta" />
          </div>
          @if (hasFilters()) {
            <button class="btn btn-ghost btn-sm" (click)="clear()"><app-icon name="x" />Limpiar</button>
          }
        </div>
        <div class="toolbar chips-bar">
          <div class="chips" role="group" aria-label="Filtrar por categoría">
            <button class="chip" [attr.aria-pressed]="category() === null" (click)="setCategory(null)">Todo</button>
            @for (cat of categories; track cat) {
              <button class="chip" [attr.aria-pressed]="category() === cat" (click)="setCategory(cat)">
                <span class="dot" [class]="'dot ' + info[cat].tone"></span>{{ info[cat].label }}
              </button>
            }
          </div>
          <span class="muted count num">{{ total() }} {{ total() === 1 ? 'evento' : 'eventos' }}</span>
        </div>

        @if (loading()) {
          <app-skeleton-rows [rows]="8" [cols]="5" />
        } @else if (error()) {
          <app-error-state [message]="error()!"><button class="btn btn-sm" (click)="load()">Reintentar</button></app-error-state>
        } @else if (events().length === 0) {
          <app-empty-state icon="clock" [title]="hasFilters() ? 'Sin eventos con estos filtros' : 'Aún no hay eventos'"
            [description]="hasFilters() ? 'Prueba con otro rango de fechas o categoría.' : 'Las acciones del sistema aparecerán aquí a medida que ocurran.'">
            @if (hasFilters()) { <button class="btn btn-sm" (click)="clear()">Limpiar filtros</button> }
          </app-empty-state>
        } @else {
          <div class="table-wrap">
            <table class="table table-cards">
              <thead>
                <tr><th>Fecha</th><th>Usuario</th><th>Acción</th><th>Registro</th><th>Cambio</th></tr>
              </thead>
              <tbody>
                @for (e of events(); track e.id) {
                  <tr>
                    <td data-label="Fecha" class="when">
                      <span class="cell-title num">{{ e.occurredAt | fecha }}</span>
                      <span class="cell-sub">{{ e.occurredAt | fecha:'relative' }}</span>
                    </td>
                    <td data-label="Usuario">
                      @if (e.actorUsername) {
                        <span class="cell-title">{{ e.actorUsername }}</span>
                        <span class="cell-sub">{{ roleLabel(e.actorRole) }}@if (e.ipAddress) { · <span class="mono">{{ e.ipAddress }}</span> }</span>
                      } @else {
                        <span class="muted">Sistema</span>
                      }
                    </td>
                    <td data-label="Acción">
                      <span class="action"><span class="dot" [class]="'dot ' + info[e.category].tone"></span>{{ e.actionLabel }}</span>
                    </td>
                    <td data-label="Registro" class="entity">{{ e.entityLabel ?? '—' }}</td>
                    <td data-label="Cambio" class="change">
                      @if (e.oldValue || e.newValue) {
                        <span class="diff">
                          @if (e.oldValue) { <span class="old">{{ pretty(e.oldValue) }}</span><app-icon name="arrow-right" [size]="12" /> }
                          <span class="new">{{ pretty(e.newValue) }}</span>
                        </span>
                      }
                      @if (e.details) { <span class="cell-sub">{{ e.details }}</span> }
                      @if (!e.oldValue && !e.newValue && !e.details) { <span class="muted">—</span> }
                    </td>
                  </tr>
                }
              </tbody>
            </table>
          </div>
          <app-pager [total]="total()" [page]="page()" [size]="pageSize" (pageChange)="goTo($event)" />
        }
      </section>
    </div>
  `,
  styles: `
    .dates { display: flex; align-items: center; gap: var(--s-2); }
    .dates .input { width: 150px; }
    .chips-bar { justify-content: space-between; }
    .count { font-size: var(--text-sm); }
    .dot { display: inline-block; width: 8px; height: 8px; border-radius: 50%; margin-right: 6px; background: var(--ink-3); flex: none; }
    .dot.danger { background: var(--danger); } .dot.info { background: var(--info); } .dot.brand { background: var(--brand); }
    .dot.ok { background: var(--ok); } .dot.warn { background: var(--warn); }
    .action { display: inline-flex; align-items: center; font-weight: 500; white-space: nowrap; }
    .when { white-space: nowrap; }
    .entity { max-width: 220px; }
    .change { max-width: 320px; }
    .diff { display: inline-flex; align-items: center; gap: 6px; flex-wrap: wrap; font-variant-numeric: tabular-nums; }
    .old { color: var(--ink-3); text-decoration: line-through; }
    .new { font-weight: 600; }
    @media (max-width: 720px) { .dates { width: 100%; } .dates .input { flex: 1; width: auto; } .entity, .change { max-width: none; } }
  `,
})
export class AuditPage implements OnInit {
  private readonly api = inject(AuditApi);
  private readonly toast = inject(ToastService);

  /** Filtro inicial opcional desde la URL (por ejemplo, desde Usuarios y roles). */
  readonly buscar = input<string>();

  protected readonly categories: AuditCategory[] = ['SECURITY', 'USERS', 'PRODUCTS', 'SALES', 'CLAIMS'];
  protected readonly info = CATEGORY_INFO;
  protected readonly pageSize = PAGE_SIZE;
  protected readonly todayIso = today();

  protected readonly events = signal<AuditEvent[]>([]);
  protected readonly total = signal(0);
  protected readonly page = signal(1);
  protected readonly loading = signal(true);
  protected readonly error = signal<string | null>(null);
  protected readonly exporting = signal(false);
  protected readonly query = signal('');
  protected readonly category = signal<AuditCategory | null>(null);
  protected readonly from = signal('');
  protected readonly to = signal('');
  protected readonly hasFilters = computed(() => !!(this.query() || this.category() || this.from() || this.to()));
  private debounce?: ReturnType<typeof setTimeout>;

  ngOnInit(): void {
    if (this.buscar()) this.query.set(this.buscar()!);
    this.load();
  }

  load(): void {
    this.loading.set(true);
    this.error.set(null);
    this.api.search({ ...this.filter(), page: this.page() - 1, size: PAGE_SIZE }).subscribe({
      next: (result) => {
        this.events.set(result.content);
        this.total.set(result.totalElements);
        this.loading.set(false);
      },
      error: (err) => {
        this.error.set(toApiError(err).message);
        this.loading.set(false);
      },
    });
  }

  protected onQuery(value: string): void {
    this.query.set(value);
    clearTimeout(this.debounce);
    this.debounce = setTimeout(() => this.reset(), 350);
  }

  protected setCategory(value: AuditCategory | null): void {
    this.category.set(value);
    this.reset();
  }

  protected setFrom(value: string): void {
    this.from.set(value);
    this.reset();
  }

  protected setTo(value: string): void {
    this.to.set(value);
    this.reset();
  }

  protected clear(): void {
    this.query.set('');
    this.category.set(null);
    this.from.set('');
    this.to.set('');
    this.reset();
  }

  protected goTo(page: number): void {
    this.page.set(page);
    this.load();
  }

  protected roleLabel(role: string | null): string {
    return role ? ROLE_LABEL[role] ?? role : 'Sin sesión';
  }

  /** Traduce valores técnicos (roles y estados) al mostrarlos. */
  protected pretty(value: string | null): string {
    if (!value) return '';
    const map: Record<string, string> = {
      ...ROLE_LABEL,
      PENDING: 'Pendiente', IN_REVIEW: 'En revisión', RESOLVED: 'Resuelto', REJECTED: 'Rechazado',
      APPROVED: 'Aprobada', EXECUTED: 'Ejecutada',
    };
    return map[value] ?? value;
  }

  protected exportCsv(): void {
    this.exporting.set(true);
    this.api.search({ ...this.filter(), page: 0, size: 500 }).subscribe({
      next: (result) => {
        this.exporting.set(false);
        downloadCsv(`historial-${today()}.csv`,
          ['Fecha', 'Usuario', 'Rol', 'Categoría', 'Acción', 'Registro', 'Valor anterior', 'Valor nuevo', 'Detalle', 'IP'],
          result.content.map((e) => [
            new Date(e.occurredAt).toLocaleString('es-PE'), e.actorUsername ?? 'Sistema', this.roleLabel(e.actorRole),
            this.info[e.category].label, e.actionLabel, e.entityLabel, this.pretty(e.oldValue), this.pretty(e.newValue),
            e.details, e.ipAddress,
          ]));
        this.toast.ok('Historial exportado', `${result.content.length} eventos`);
      },
      error: (err) => {
        this.exporting.set(false);
        this.toast.error('No se pudo exportar', toApiError(err).message);
      },
    });
  }

  private reset(): void {
    this.page.set(1);
    this.load();
  }

  private filter(): AuditFilter {
    return { category: this.category(), q: this.query().trim(), from: this.from(), to: this.to() };
  }
}
