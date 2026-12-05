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
      className="fixed inset-0 z-50 flex items-center justify-center bg-slate-900/50 p-4"
    >
      <div className="bg-white rounded-xl border border-[#E2E8F0] shadow-xl max-w-md w-full p-6 space-y-4">
        <h3 className="text-lg font-semibold text-[#0F172A]">{title}</h3>
        <p className="text-sm text-[#64748B]">{message}</p>
        <div className="flex items-center justify-end gap-3 pt-2">
          <button
            type="button"
            onClick={onCancel}
            disabled={loading}
            className="px-4 h-11 rounded-lg border border-[#CBD5E1] text-sm font-semibold text-[#0F172A] hover:bg-slate-50 cursor-pointer"
          >
            {cancelLabel}
          </button>
          <button
            type="button"
            onClick={onConfirm}
            disabled={loading}
            className={`px-4 h-11 rounded-lg text-sm font-semibold text-white disabled:opacity-60 cursor-pointer ${
              danger ? 'bg-[#DC2626] hover:bg-red-700' : 'bg-[#1677FF] hover:bg-[#0958D9]'
            }`}
          >
            {loading ? 'Processing...' : confirmLabel}
          </button>
        </div>
      </div>
    </div>
  );
}
