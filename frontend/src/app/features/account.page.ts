import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core';
import { toSignal } from '@angular/core/rxjs-interop';
import { AbstractControl, FormBuilder, ReactiveFormsModule, ValidationErrors, Validators } from '@angular/forms';
import { UserApi } from '../core/api';
import { AuthService } from '../core/auth/auth.service';
import { toApiError } from '../core/http-error';
import { User } from '../core/models';
import { ToastService } from '../core/toast.service';
import { FieldError } from '../shared/field-error';
import { applyServerErrors, touchAll } from '../shared/forms';
import { Icon } from '../shared/icon';
import { FechaPipe } from '../shared/pipes';
import { StatusBadge } from '../shared/status-badge';

function confirmMatches(group: AbstractControl): ValidationErrors | null {
  const next = group.get('newPassword');
  const confirm = group.get('confirm');
  if (!next || !confirm || !confirm.value) return null;
  const others = { ...(confirm.errors ?? {}) };
  delete others['mismatch'];
  confirm.setErrors(next.value !== confirm.value ? { ...others, mismatch: true } : Object.keys(others).length ? others : null);
  return null;
}

/** Perfil de la cuenta y cambio de contraseña (todos los roles). */
@Component({
  selector: 'app-account-page',
  imports: [ReactiveFormsModule, FieldError, Icon, FechaPipe, StatusBadge],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <div class="page narrow">
      <header class="page-header">
        <div>
          <span class="eyebrow">Mi cuenta</span>
          <h1>Perfil y seguridad</h1>
          <p>Revisa los datos de tu cuenta y cambia tu contraseña cuando lo necesites.</p>
        </div>
      </header>

      <div class="stack-lg">
        <section class="card">
          <header class="card-header"><div><h2>Datos de la cuenta</h2><p>Para cambiar tu rol o correo, contacta al administrador.</p></div></header>
          <div class="card-body">
            @if (user(); as u) {
              <dl class="facts">
                <div><dt>Usuario</dt><dd>{{ u.username }}</dd></div>
                <div><dt>Correo</dt><dd>{{ u.email }}</dd></div>
                <div><dt>Rol</dt><dd><app-status [value]="u.role" /></dd></div>
                <div><dt>Último acceso</dt><dd>{{ u.lastLoginAt | fecha }}</dd></div>
              </dl>
            } @else {
              <div class="facts">@for (i of [1,2,3,4]; track i) { <div class="stack-sm"><span class="skeleton" style="width: 40%; height: 10px"></span><span class="skeleton" style="height: 16px"></span></div> }</div>
            }
          </div>
        </section>

        <form class="card" [formGroup]="form" (ngSubmit)="submit()" novalidate>
          <header class="card-header"><div><h2>Cambiar contraseña</h2><p>Al guardarla se cerrarán todas tus sesiones abiertas.</p></div></header>
          <div class="card-body stack">
            <p class="form-legend"><span class="req" aria-hidden="true">*</span> Campos obligatorios</p>
            <div class="field">
              <label for="currentPassword">Contraseña actual <span class="req" aria-hidden="true">*</span></label>
              <input id="currentPassword" class="input" type="password" formControlName="currentPassword" autocomplete="current-password" aria-required="true" />
              <app-field-error [control]="form.controls.currentPassword" label="La contraseña actual" />
            </div>
            <div class="form-grid">
              <div class="field">
                <label for="newPassword">Nueva contraseña <span class="req" aria-hidden="true">*</span></label>
                <input id="newPassword" class="input" type="password" formControlName="newPassword" autocomplete="new-password" aria-required="true" />
                <div class="meter" [attr.data-level]="strength()" aria-hidden="true"><span></span><span></span><span></span></div>
                <span class="hint">{{ strengthLabel() }}</span>
                <app-field-error [control]="form.controls.newPassword" label="La nueva contraseña" />
              </div>
              <div class="field">
                <label for="confirm">Repite la nueva contraseña <span class="req" aria-hidden="true">*</span></label>
                <input id="confirm" class="input" type="password" formControlName="confirm" autocomplete="new-password" aria-required="true" />
                <app-field-error [control]="form.controls.confirm" label="La confirmación" />
              </div>
            </div>
            @if (error()) {
              <div class="alert alert-danger" role="alert"><app-icon name="alert-circle" [size]="18" />
                <div><strong>No se pudo cambiar la contraseña</strong>{{ error() }}</div></div>
            }
          </div>
          <div class="card-footer">
            <span><app-icon name="shield" [size]="14" /> Mínimo 8 caracteres, distinta de la actual.</span>
            <button class="btn btn-primary" type="submit" [disabled]="saving()">
              @if (saving()) { <span class="spinner"></span> Guardando… } @else { Cambiar contraseña }
            </button>
          </div>
        </form>
      </div>
    </div>
  `,
  styles: `
    .narrow { max-width: 760px; }
    .facts { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: var(--s-4) var(--s-6); margin: 0; }
    dt { font-size: var(--text-xs); color: var(--ink-3); }
    dd { margin: 4px 0 0; font-weight: 500; }
    .card-footer span { display: inline-flex; align-items: center; gap: 6px; }
    .meter { display: grid; grid-template-columns: repeat(3, 1fr); gap: 4px; }
    .meter span { height: 4px; border-radius: 4px; background: var(--surface-sunken); }
    .meter[data-level="1"] span:nth-child(-n + 1) { background: var(--danger); }
    .meter[data-level="2"] span:nth-child(-n + 2) { background: var(--warn); }
    .meter[data-level="3"] span { background: var(--ok); }
    @media (max-width: 640px) { .facts { grid-template-columns: 1fr; } .card-footer { flex-direction: column; align-items: stretch; } }
  `,
})
export class AccountPage {
  private readonly fb = inject(FormBuilder);
  private readonly users = inject(UserApi);
  private readonly auth = inject(AuthService);
  private readonly toast = inject(ToastService);

  protected readonly user = signal<User | null>(null);
  protected readonly saving = signal(false);
  protected readonly error = signal<string | null>(null);

  protected readonly form = this.fb.nonNullable.group(
    {
      currentPassword: ['', Validators.required],
      newPassword: ['', [Validators.required, Validators.minLength(8), Validators.maxLength(72)]],
      confirm: ['', Validators.required],
    },
    { validators: confirmMatches },
  );

  private readonly newPassword = toSignal(this.form.controls.newPassword.valueChanges, { initialValue: '' });
  protected readonly strength = computed(() => {
    const value = this.newPassword();
    if (!value) return 0;
    let score = value.length >= 8 ? 1 : 0;
    if (/[A-Z]/.test(value) && /[a-z]/.test(value)) score++;
    if (/\d/.test(value) && /[^A-Za-z0-9]/.test(value)) score++;
    return Math.max(1, score);
  });
  protected readonly strengthLabel = computed(
    () => ['Mínimo 8 caracteres.', 'Seguridad baja.', 'Seguridad media.', 'Contraseña segura.'][this.strength()],
  );

  constructor() {
    this.auth.me().subscribe({ next: (user) => this.user.set(user) });
  }

  submit(): void {
    this.error.set(null);
    touchAll(this.form);
    this.form.updateValueAndValidity();
    if (this.form.invalid) return;
    this.saving.set(true);
    const { currentPassword, newPassword } = this.form.getRawValue();
    this.users.changeOwnPassword(currentPassword, newPassword).subscribe({
      next: () => {
        this.saving.set(false);
        this.toast.ok('Contraseña actualizada', 'Inicia sesión con tu nueva contraseña.');
        this.auth.logout();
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
