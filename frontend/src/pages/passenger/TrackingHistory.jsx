import { History, Navigation, Trash2 } from 'lucide-react';
import { useCallback, useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import { ConfirmModal } from '../../components/common/ConfirmModal';
import { LoginRequiredCard } from '../../components/common/LoginRequiredCard';
import { SkeletonCard } from '../../components/common/SkeletonCard';
import { StatusBadge } from '../../components/common/StatusBadge';
import { useAuth } from '../../hooks/useAuth';
import { extractErrorMessage } from '../../services/api';
import { passengerService } from '../../services/passengerService';
import { formatTimestamp } from '../../utils/formatters';

export function TrackingHistory() {
  const { isAuthenticated } = useAuth();
  const [records, setRecords] = useState([]);
  const [page, setPage] = useState(0);
  const [totalPages, setTotalPages] = useState(0);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState(null);
  const [deleteTarget, setDeleteTarget] = useState(null);
  const [busy, setBusy] = useState(false);

  const load = useCallback(async () => {
    if (!isAuthenticated) {
      setLoading(false);
      return;
    }
    setLoading(true);
    setError(null);
    try {
      const res = await passengerService.getHistory(page, 10);
      setRecords(res?.content || []);
      setTotalPages(res?.totalPages || 0);
    } catch (err) {
      setError(extractErrorMessage(err));
    } finally {
      setLoading(false);
    }
  }, [page, isAuthenticated]);

  useEffect(() => {
    load();
  }, [load]);

  const handleDelete = async () => {
    if (!deleteTarget) return;
    setBusy(true);
    try {
      await passengerService.deleteHistory(deleteTarget.trackingId);
      setDeleteTarget(null);
      await load();
    } catch (err) {
      setError(extractErrorMessage(err));
    } finally {
      setBusy(false);
    }
  };

  if (!isAuthenticated) {
    return (
      <div className="space-y-6">
        <div>
          <h1 className="text-2xl font-semibold text-[#0F172A]">Tracking History</h1>
          <p className="text-sm text-[#64748B]">Your past and active bus tracking sessions</p>
        </div>
        <LoginRequiredCard
          icon={History}
          title="Login to View Your Tracking History"
          description="Save and revisit buses you track across devices by signing in. Live bus tracking is always free without an account."
        />
      </div>
    );
  }

  return (
    <div className="space-y-6">
      <div>
        <h1 className="text-2xl font-semibold text-[#0F172A]">Tracking History</h1>
        <p className="text-sm text-[#64748B]">Your past and active bus tracking sessions</p>
      </div>

      {error && <div className="p-3.5 rounded-xl bg-red-50 border border-red-200 text-sm text-[#DC2626]">{error}</div>}

      {loading ? (
        <SkeletonCard lines={5} />
      ) : records.length === 0 ? (
        <div className="bg-white border border-[#E2E8F0] rounded-xl p-10 text-center space-y-2">
          <History className="w-9 h-9 text-[#94A3B8] mx-auto" />
          <h2 className="text-base font-semibold text-[#0F172A]">No Tracking History Yet</h2>
          <p className="text-sm text-[#64748B]">Buses you track live will be saved here.</p>
        </div>
      ) : (
        <>
          {/* Desktop Table */}
          <div className="hidden md:block bg-white border border-[#E2E8F0] rounded-xl overflow-hidden">
            <table className="w-full text-left text-sm">
              <thead className="bg-[#F8F9FB] border-b border-[#E2E8F0] text-xs font-semibold text-[#64748B] uppercase">
                <tr>
                  <th className="px-5 py-3.5">Tracked Bus</th>
                  <th className="px-5 py-3.5">Pickup → Destination</th>
                  <th className="px-5 py-3.5">Started</th>
                  <th className="px-5 py-3.5">Ended</th>
                  <th className="px-5 py-3.5">Status</th>
                  <th className="px-5 py-3.5 text-right">Actions</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-[#E2E8F0]">
                {records.map((r) => (
                  <tr key={r.trackingId} className="hover:bg-slate-50">
                    <td className="px-5 py-3.5">
                      <p className="font-semibold text-[#0F172A]">{r.busName}</p>
                      <p className="text-xs font-mono text-[#64748B]">{r.registrationNumber}</p>
                    </td>
                    <td className="px-5 py-3.5 text-xs text-[#0F172A]">
                      {r.pickupName} → {r.passengerDestinationName}
                    </td>
                    <td className="px-5 py-3.5 text-xs text-[#64748B]">{formatTimestamp(r.trackingStartedAt)}</td>
                    <td className="px-5 py-3.5 text-xs text-[#64748B]">{formatTimestamp(r.trackingEndedAt)}</td>
                    <td className="px-5 py-3.5">
                      <StatusBadge status={r.trackingLifecycleStatus} />
                    </td>
                    <td className="px-5 py-3.5 text-right space-x-2">
                      {r.tripStatus === 'ACTIVE' && (
                        <Link
                          to={`/passenger/live-tracking?trackingId=${r.trackingId}`}
                          className="inline-flex items-center gap-1 px-3 py-1.5 rounded-lg bg-amber-50 text-[#D97706] text-xs font-semibold"
                        >
                          <Navigation className="w-3.5 h-3.5" />
                          Resume
                        </Link>
                      )}
                      <button
                        type="button"
                        onClick={() => setDeleteTarget(r)}
                        aria-label="Delete history record"
                        className="inline-flex items-center gap-1 px-3 py-1.5 rounded-lg border border-red-200 text-[#DC2626] hover:bg-red-50 text-xs font-semibold cursor-pointer"
                      >
                        <Trash2 className="w-3.5 h-3.5" />
                        Delete
                      </button>
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>

          {/* Mobile Cards */}
          <div className="md:hidden space-y-3">
            {records.map((r) => (
              <div key={r.trackingId} className="bg-white border border-[#E2E8F0] rounded-2xl p-4 space-y-2.5 min-w-0">
                <div className="flex items-start justify-between gap-2">
                  <p className="font-semibold text-sm text-[#0F172A] break-words min-w-0">
                    {r.busName} ({r.registrationNumber})
                  </p>
                  <StatusBadge status={r.trackingLifecycleStatus} />
                </div>
                <p className="text-xs text-[#64748B] break-words">
                  {r.pickupName} → {r.passengerDestinationName}
                </p>
                <p className="text-xs text-[#64748B]">{formatTimestamp(r.trackingStartedAt)}</p>
                <div className="flex flex-col sm:flex-row items-stretch sm:items-center gap-2 pt-1">
                  {r.tripStatus === 'ACTIVE' && (
                    <Link
                      to={`/passenger/live-tracking?trackingId=${r.trackingId}`}
                      className="w-full sm:flex-1 min-h-[44px] rounded-lg bg-[#F5A623] text-white text-xs font-semibold inline-flex items-center justify-center"
                    >
                      Resume Tracking
                    </Link>
                  )}
                  <button
                    type="button"
                    onClick={() => setDeleteTarget(r)}
                    className="w-full sm:w-auto px-4 min-h-[44px] rounded-lg border border-red-200 text-[#DC2626] text-xs font-semibold cursor-pointer"
                  >
                    Delete
                  </button>
                </div>
              </div>
            ))}
          </div>

          {totalPages > 1 && (
            <div className="flex items-center justify-end gap-2">
              <button
                type="button"
                disabled={page === 0}
                onClick={() => setPage((p) => p - 1)}
                className="px-3.5 h-9 rounded-lg border border-[#CBD5E1] text-xs font-semibold disabled:opacity-50 cursor-pointer"
              >
                Previous
              </button>
              <span className="text-xs text-[#64748B]">
                Page {page + 1} of {totalPages}
              </span>
              <button
                type="button"
                disabled={page + 1 >= totalPages}
                onClick={() => setPage((p) => p + 1)}
                className="px-3.5 h-9 rounded-lg border border-[#CBD5E1] text-xs font-semibold disabled:opacity-50 cursor-pointer"
              >
                Next
              </button>
            </div>
          )}
        </>
      )}

      <ConfirmModal
        open={Boolean(deleteTarget)}
        title="Delete Tracking Record"
        message={`Delete tracking history for ${deleteTarget?.busName}?`}
        confirmLabel="Delete"
        danger
        loading={busy}
        onConfirm={handleDelete}
        onCancel={() => setDeleteTarget(null)}
      />
    </div>
  );
}
