import { Bell, XCircle } from 'lucide-react';
import { useCallback, useEffect, useState } from 'react';
import { LoginRequiredCard } from '../../components/common/LoginRequiredCard';
import { SkeletonCard } from '../../components/common/SkeletonCard';
import { StatusBadge } from '../../components/common/StatusBadge';
import { useAuth } from '../../hooks/useAuth';
import { useWebSocket } from '../../hooks/useWebSocket';
import { extractErrorMessage } from '../../services/api';
import { pickupService } from '../../services/passengerService';
import { formatTimestamp } from '../../utils/formatters';

export function PassengerPickupRequests() {
  const { isAuthenticated } = useAuth();
  const { subscribe } = useWebSocket();
  const [requests, setRequests] = useState([]);
  const [page, setPage] = useState(0);
  const [totalPages, setTotalPages] = useState(0);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState(null);
  const [cancellingId, setCancellingId] = useState(null);

  const load = useCallback(async () => {
    if (!isAuthenticated) {
      setLoading(false);
      return;
    }
    setLoading(true);
    setError(null);
    try {
      const res = await pickupService.getMyRequests(page, 10);
      setRequests(res?.content || []);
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

  useEffect(() => {
    if (!isAuthenticated) return;
    const unsub = subscribe('/user/queue/pickup-requests', (updated) => {
      setRequests((prev) => prev.map((r) => (r.id === updated.id ? updated : r)));
    });
    return () => unsub();
  }, [subscribe, isAuthenticated]);

  const handleCancel = async (id) => {
    setCancellingId(id);
    setError(null);
    try {
      const updated = await pickupService.cancel(id);
      setRequests((prev) => prev.map((r) => (r.id === id ? updated : r)));
    } catch (err) {
      setError(extractErrorMessage(err));
    } finally {
      setCancellingId(null);
    }
  };

  if (!isAuthenticated) {
    return (
      <div className="space-y-6">
        <div>
          <h1 className="text-2xl font-semibold text-[#0F172A]">Pickup Requests</h1>
          <p className="text-sm text-[#64748B]">Manage your roadside pickup notifications sent to bus drivers</p>
        </div>
        <LoginRequiredCard
          icon={Bell}
          title="Login to Manage Pickup Requests"
          description="Notify bus drivers of your pickup point and view real-time driver responses by signing in. Live bus tracking is always free without an account."
        />
      </div>
    );
  }

  return (
    <div className="space-y-6">
      <div>
        <h1 className="text-2xl font-semibold text-[#0F172A]">Pickup Requests</h1>
        <p className="text-sm text-[#64748B]">Manage your roadside pickup notifications sent to bus drivers</p>
      </div>

      {error && <div className="p-3.5 rounded-xl bg-red-50 border border-red-200 text-sm text-[#DC2626]">{error}</div>}

      {loading ? (
        <SkeletonCard lines={4} />
      ) : requests.length === 0 ? (
        <div className="bg-white border border-[#E2E8F0] rounded-xl p-10 text-center space-y-2">
          <Bell className="w-9 h-9 text-[#94A3B8] mx-auto" />
          <h2 className="text-base font-semibold text-[#0F172A]">No Pickup Requests</h2>
          <p className="text-sm text-[#64748B]">You can send a pickup request directly from the Live Tracking screen.</p>
        </div>
      ) : (
        <div className="space-y-3">
          {requests.map((req) => (
            <div
              key={req.id}
              className="bg-white border border-[#E2E8F0] rounded-2xl p-4 sm:p-6 flex flex-col sm:flex-row sm:items-center sm:justify-between gap-3.5"
            >
              <div className="space-y-1.5 min-w-0 flex-1">
                <div className="flex items-start justify-between sm:justify-start gap-2">
                  <span className="text-sm font-semibold text-[#0F172A] break-words min-w-0">
                    {req.busName} ({req.registrationNumber})
                  </span>
                  <StatusBadge status={req.status} />
                </div>
                <p className="text-xs text-[#64748B] break-words">
                  Pickup: <strong>{req.pickupName}</strong> • {req.routeName}
                </p>
                {req.status === 'ACKNOWLEDGED' && (
                  <p className="text-xs text-emerald-700 break-words">{req.disclaimer}</p>
                )}
                <p className="text-xs text-[#94A3B8]">Requested {formatTimestamp(req.requestedAt)}</p>
              </div>

              {req.status === 'PENDING' && (
                <button
                  type="button"
                  disabled={cancellingId === req.id}
                  onClick={() => handleCancel(req.id)}
                  className="w-full sm:w-auto px-4 min-h-[44px] sm:min-h-0 sm:h-10 rounded-lg border border-red-200 text-[#DC2626] hover:bg-red-50 text-xs font-semibold inline-flex items-center justify-center gap-1.5 cursor-pointer shrink-0"
                >
                  <XCircle className="w-4 h-4" />
                  Cancel Request
                </button>
              )}
            </div>
          ))}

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
        </div>
      )}
    </div>
  );
}
