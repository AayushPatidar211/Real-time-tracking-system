export function ConfirmModal({
  open,
  title,
  message,
  confirmLabel = 'Confirm',
  cancelLabel = 'Cancel',
  danger = false,
  loading = false,
  onConfirm,
  onCancel,
}) {
  if (!open) return null;

  return (
    <div
      role="dialog"
      aria-modal="true"
      className="fixed inset-0 z-[1100] flex items-center justify-center bg-slate-900/50 p-3 sm:p-4"
    >
      <div className="bg-white rounded-2xl border border-[#E2E8F0] shadow-xl w-[calc(100%-1.5rem)] max-w-lg max-h-[90dvh] overflow-y-auto p-4 sm:p-6 space-y-4">
        <h3 className="text-lg font-semibold text-[#0F172A]">{title}</h3>
        <p className="text-sm text-[#64748B] break-words">{message}</p>
        <div className="flex flex-col-reverse sm:flex-row sm:items-center sm:justify-end gap-2.5 sm:gap-3 pt-2">
          <button
            type="button"
            onClick={onCancel}
            disabled={loading}
            className="w-full sm:w-auto px-4 min-h-[44px] rounded-lg border border-[#CBD5E1] text-sm font-semibold text-[#0F172A] hover:bg-slate-50 cursor-pointer"
          >
            {cancelLabel}
          </button>
          <button
            type="button"
            onClick={onConfirm}
            disabled={loading}
            className={`w-full sm:w-auto px-4 min-h-[44px] rounded-lg text-sm font-semibold text-white disabled:opacity-60 cursor-pointer ${
              danger ? 'bg-[#DC2626] hover:bg-red-700' : 'bg-[#F5A623] hover:bg-[#E09416]'
            }`}
          >
            {loading ? 'Processing...' : confirmLabel}
          </button>
        </div>
      </div>
    </div>
  );
}
