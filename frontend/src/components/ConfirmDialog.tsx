'use client';

import { useEffect, useId, useRef } from 'react';
import styles from './AdminShell.module.css';

interface ConfirmDialogProps {
  open: boolean;
  title: string;
  description: React.ReactNode;
  confirmLabel: string;
  confirmingLabel?: string;
  cancelLabel?: string;
  confirming?: boolean;
  confirmIcon?: React.ReactNode;
  onCancel: () => void;
  onConfirm: () => void;
  onAfterCloseFocusFallback?: () => void;
}

const FOCUSABLE_SELECTOR =
  'button:not([disabled]), [href], input:not([disabled]), select:not([disabled]), textarea:not([disabled]), [tabindex]:not([tabindex="-1"])';

/**
 * Accessible confirmation dialog (docs/04-ui-ux-design.md §1.3):
 * - Moves initial focus into the dialog (Cancel button by default for destructive safety)
 * - Traps Tab / Shift+Tab focus within the dialog
 * - Closes on Escape (when not busy)
 * - Restores focus to the triggering element on close (or invokes fallback if trigger was removed)
 */
export function ConfirmDialog({
  open,
  title,
  description,
  confirmLabel,
  confirmingLabel = 'Đang xử lý…',
  cancelLabel = 'Hủy',
  confirming = false,
  confirmIcon,
  onCancel,
  onConfirm,
  onAfterCloseFocusFallback,
}: ConfirmDialogProps) {
  const titleId = useId();
  const descId = useId();
  const dialogRef = useRef<HTMLDivElement | null>(null);
  const cancelBtnRef = useRef<HTMLButtonElement | null>(null);
  const previousFocusRef = useRef<HTMLElement | null>(null);
  const wasOpenRef = useRef(false);

  useEffect(() => {
    if (open) {
      if (!wasOpenRef.current) {
        previousFocusRef.current =
          document.activeElement instanceof HTMLElement ? document.activeElement : null;
        wasOpenRef.current = true;
      }
      // Move focus to the Cancel button on open
      const frame = requestAnimationFrame(() => {
        if (cancelBtnRef.current && !cancelBtnRef.current.disabled) {
          cancelBtnRef.current.focus();
        } else {
          dialogRef.current?.focus();
        }
      });
      return () => cancelAnimationFrame(frame);
    }

    if (wasOpenRef.current) {
      wasOpenRef.current = false;
      const prev = previousFocusRef.current;
      previousFocusRef.current = null;
      if (prev && prev.isConnected && !(prev as HTMLButtonElement).disabled) {
        prev.focus();
      } else {
        onAfterCloseFocusFallback?.();
      }
    }
  }, [open, onAfterCloseFocusFallback]);

  useEffect(() => {
    if (!open) return;

    function handleKeyDown(event: KeyboardEvent) {
      if (event.key === 'Escape') {
        if (!confirming) {
          event.preventDefault();
          onCancel();
        }
        return;
      }

      if (event.key !== 'Tab') return;
      const container = dialogRef.current;
      if (!container) return;

      const focusables = Array.from(
        container.querySelectorAll<HTMLElement>(FOCUSABLE_SELECTOR),
      );
      if (focusables.length === 0) {
        event.preventDefault();
        container.focus();
        return;
      }

      const first = focusables[0];
      const last = focusables[focusables.length - 1];
      const active = document.activeElement as HTMLElement | null;

      if (event.shiftKey) {
        if (!active || active === first || !container.contains(active)) {
          event.preventDefault();
          last.focus();
        }
      } else if (!active || active === last || !container.contains(active)) {
        event.preventDefault();
        first.focus();
      }
    }

    document.addEventListener('keydown', handleKeyDown);
    return () => document.removeEventListener('keydown', handleKeyDown);
  }, [open, confirming, onCancel]);

  if (!open) {
    return null;
  }

  return (
    <div
      className={styles.modalBackdrop}
      role="presentation"
      onClick={() => {
        if (!confirming) onCancel();
      }}
    >
      <div
        ref={dialogRef}
        role="dialog"
        aria-modal="true"
        aria-labelledby={titleId}
        aria-describedby={descId}
        tabIndex={-1}
        className={styles.modalDialog}
        onClick={(e) => e.stopPropagation()}
      >
        <h2 id={titleId} style={{ fontSize: 'var(--text-h3)', marginBottom: 'var(--space-2)' }}>
          {title}
        </h2>
        <div
          id={descId}
          style={{ margin: 0, color: 'var(--color-muted)', fontSize: 'var(--text-small)' }}
        >
          {description}
        </div>
        <div className={styles.modalActions}>
          <button
            ref={cancelBtnRef}
            type="button"
            disabled={confirming}
            onClick={onCancel}
            className={styles.btnSecondary}
          >
            {cancelLabel}
          </button>
          <button
            type="button"
            disabled={confirming}
            onClick={onConfirm}
            className={styles.btnDanger}
          >
            {confirmIcon}
            <span>{confirming ? confirmingLabel : confirmLabel}</span>
          </button>
        </div>
      </div>
    </div>
  );
}
