import { History } from 'lucide-react';
import { useCallback, useEffect, useState } from 'react';
import { SkeletonCard } from '../../components/common/SkeletonCard';
import { StatusBadge } from '../../components/common/StatusBadge';
import { extractErrorMessage } from '../../services/api';
import { tripService } from '../../services/tripService';
import { formatDistance, formatDuration, formatTimestamp } from '../../utils/formatters';

export function TripHistory() {
  const [trips, setTrips] = useState([]);
  const [page, setPage] = useState(0);
  const [totalPages, setTotalPages] = useState(0);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState(null);

  const load = useCallback(async () => {
    setLoading(true);
    setError(null);
    try {
      const res = await tripService.getHistory(page, 10);
      setTrips(res?.content || []);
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

  const computeDuration = (start, end) => {
    if (!start || !end) return '—';
    const secs = Math.max(0, Math.floor((new Date(end).getTime() - new Date(start).getTime()) / 1000));
    return formatDuration(secs);
  };

  return (
    <div className="space-y-6">
      <div>
        <h1 className="text-2xl font-semibold text-[#0F172A]">Driver Trip History</h1>
        <p className="text-sm text-[#64748B]">Review past completed, interrupted, and expired bus trips.</p>
      </div>

      {error && <div className="p-3.5 rounded-xl bg-red-50 border border-red-200 text-sm text-[#DC2626]">{error}</div>}

      {loading ? (
        <SkeletonCard lines={5} />
      ) : trips.length === 0 ? (
        <div className="bg-white border border-[#E2E8F0] rounded-xl p-10 text-center space-y-2">
          <History className="w-9 h-9 text-[#94A3B8] mx-auto" />
          <h2 className="text-base font-semibold text-[#0F172A]">No Trip History Yet</h2>
          <p className="text-sm text-[#64748B]">Completed and interrupted trips will appear here.</p>
        </div>
      ) : (
        <>
          {/* Desktop Table */}
          <div className="hidden md:block bg-white border border-[#E2E8F0] rounded-xl overflow-hidden">
            <table className="w-full text-left text-sm">
              <thead className="bg-[#F8F9FB] border-b border-[#E2E8F0] text-xs font-semibold text-[#64748B] uppercase">
                <tr>
                  <th className="px-5 py-3.5">Bus</th>
                  <th className="px-5 py-3.5">Route</th>
                  <th className="px-5 py-3.5">Started</th>
                  <th className="px-5 py-3.5">Ended</th>
                  <th className="px-5 py-3.5">Duration</th>
                  <th className="px-5 py-3.5">Distance</th>
                  <th className="px-5 py-3.5">Status</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-[#E2E8F0]">
                {trips.map((t) => (
                  <tr key={t.id} className="hover:bg-slate-50">
                    <td className="px-5 py-3.5">
                      <p className="font-semibold text-[#0F172A]">{t.busName}</p>
                      <p className="text-xs font-mono text-[#64748B]">{t.registrationNumber}</p>
                    </td>
                    <td className="px-5 py-3.5">
                      <p className="font-medium text-[#0F172A]">
                        {t.startName} → {t.destinationName}
                      </p>
                      {t.interruptionReason && <p className="text-xs text-[#DC2626]">{t.interruptionReason}</p>}
                    </td>
                    <td className="px-5 py-3.5 text-xs text-[#64748B]">{formatTimestamp(t.startedAt)}</td>
                    <td className="px-5 py-3.5 text-xs text-[#64748B]">{formatTimestamp(t.endedAt)}</td>
                    <td className="px-5 py-3.5 text-xs font-medium">{computeDuration(t.startedAt, t.endedAt)}</td>
                    <td className="px-5 py-3.5 text-xs font-medium">{formatDistance(t.distanceMeters)}</td>
                    <td className="px-5 py-3.5">
                      <StatusBadge status={t.status} />
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>

          {/* Mobile Cards */}
          <div className="md:hidden space-y-3">
            {trips.map((t) => (
              <div key={t.id} className="bg-white border border-[#E2E8F0] rounded-2xl p-4 space-y-2 min-w-0">
                <div className="flex items-start justify-between gap-2">
                  <p className="font-semibold text-sm text-[#0F172A] break-words min-w-0">
                    {t.busName} ({t.registrationNumber})
                  </p>
                  <StatusBadge status={t.status} />
                </div>
                <p className="text-xs text-[#64748B] break-words">
                  {t.startName} → {t.destinationName}
                </p>
                <p className="text-xs text-[#64748B]">
                  {formatTimestamp(t.startedAt)} • {computeDuration(t.startedAt, t.endedAt)} •{' '}
                  {formatDistance(t.distanceMeters)}
                </p>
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
    </div>
  );
}
