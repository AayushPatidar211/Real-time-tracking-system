import { AlertTriangle, Bell, Check, X } from 'lucide-react';
import { useCallback, useEffect, useState } from 'react';
import { SkeletonCard } from '../../components/common/SkeletonCard';
import { StatusBadge } from '../../components/common/StatusBadge';
import { useWebSocket } from '../../hooks/useWebSocket';
import { extractErrorMessage } from '../../services/api';
import { pickupService } from '../../services/passengerService';
import { formatTimestamp } from '../../utils/formatters';

export function DriverPickupRequests() {
  const { subscribe } = useWebSocket();
  const [requests, setRequests] = useState([]);
  const [page, setPage] = useState(0);
  const [totalPages, setTotalPages] = useState(0);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState(null);
  const [busyId, setBusyId] = useState(null);

  const load = useCallback(async () => {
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
  }, [page]);

  useEffect(() => {
    load();
  }, [load]);

  useEffect(() => {
    const unsub = subscribe('/user/queue/pickup-requests', (incoming) => {
      setRequests((prev) => {
        const exists = prev.some((r) => r.id === incoming.id);
        if (exists) {
          return prev.map((r) => (r.id === incoming.id ? incoming : r));
        }
        return [incoming, ...prev];
      });
    });
    return () => unsub();
  }, [subscribe]);

  const handleRespond = async (id, status) => {
    setBusyId(id);
    setError(null);
    try {
      const updated = await pickupService.respond(id, status);
      setRequests((prev) => prev.map((r) => (r.id === id ? updated : r)));
    } catch (err) {
      setError(extractErrorMessage(err));
    } finally {
      setBusyId(null);
    }
  };

  return (
    <div className="space-y-6">
      <div>
        <h1 className="text-2xl font-semibold text-[#0F172A]">Passenger Pickup Requests</h1>
        <p className="text-sm text-[#64748B]">Review roadside or stop pickup requests from passengers along your active route.</p>
      </div>

      <div className="bg-amber-50 border border-amber-200 rounded-xl p-3.5 text-xs text-amber-900 flex items-start gap-2.5">
        <AlertTriangle className="w-4 h-4 text-amber-600 shrink-0 mt-0.5" />
        <span>
          <strong>Safety First:</strong> Only respond to pickup requests when safely stopped. Acknowledgement indicates
          pickup awareness only and does not guarantee boarding or seat availability.
        </span>
      </div>

      {error && <div className="p-3.5 rounded-xl bg-red-50 border border-red-200 text-sm text-[#DC2626]">{error}</div>}

      {loading ? (
        <SkeletonCard lines={4} />
      ) : requests.length === 0 ? (
        <div className="bg-white border border-[#E2E8F0] rounded-xl p-10 text-center space-y-2">
          <Bell className="w-9 h-9 text-[#94A3B8] mx-auto" />
          <h2 className="text-base font-semibold text-[#0F172A]">No Pickup Requests Yet</h2>
          <p className="text-sm text-[#64748B]">Requests sent by passengers for your active trips will appear here live.</p>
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
                  <span className="text-sm font-semibold text-[#0F172A] break-words min-w-0">{req.passengerName}</span>
                  <StatusBadge status={req.status} />
                </div>
                <p className="text-xs text-[#64748B] break-words">
                  Bus: {req.busName} ({req.registrationNumber}) • Pickup: <strong>{req.pickupName}</strong>
                </p>
                {req.note && <p className="text-xs text-[#0F172A] break-words">Note: {req.note}</p>}
                <p className="text-xs text-[#94A3B8]">Requested {formatTimestamp(req.requestedAt)}</p>
              </div>

              {req.status === 'PENDING' && (
                <div className="grid grid-cols-2 sm:flex sm:items-center gap-2 w-full sm:w-auto shrink-0">
                  <button
                    type="button"
                    disabled={busyId === req.id}
                    onClick={() => handleRespond(req.id, 'ACKNOWLEDGED')}
                    className="px-4 min-h-[44px] sm:min-h-0 sm:h-10 rounded-lg bg-[#16A34A] hover:bg-emerald-700 text-white text-xs font-semibold inline-flex items-center justify-center gap-1.5 cursor-pointer"
                  >
                    <Check className="w-4 h-4" />
                    Acknowledge
                  </button>
                  <button
                    type="button"
                    disabled={busyId === req.id}
                    onClick={() => handleRespond(req.id, 'DECLINED')}
                    className="px-4 min-h-[44px] sm:min-h-0 sm:h-10 rounded-lg border border-red-200 text-[#DC2626] hover:bg-red-50 text-xs font-semibold inline-flex items-center justify-center gap-1.5 cursor-pointer"
                  >
                    <X className="w-4 h-4" />
                    Decline
                  </button>
                </div>
              )}
            </div>
          ))}

          {totalPages > 1 && (
            <div className="flex items-center justify-end gap-2 pt-2">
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
