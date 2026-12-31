import { Bus, Pencil, Plus, Trash2 } from 'lucide-react';
import { useCallback, useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import { ConfirmModal } from '../../components/common/ConfirmModal';
import { SkeletonCard } from '../../components/common/SkeletonCard';
import { StatusBadge } from '../../components/common/StatusBadge';
import { extractErrorMessage } from '../../services/api';
import { busService } from '../../services/busService';

export function MyBuses() {
  const [buses, setBuses] = useState([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState(null);
  const [editingBus, setEditingBus] = useState(null);
  const [editForm, setEditForm] = useState({ busName: '', registrationNumber: '' });
  const [deleteTarget, setDeleteTarget] = useState(null);
  const [actionBusy, setActionBusy] = useState(false);

  const load = useCallback(async () => {
    setLoading(true);
    setError(null);
    try {
      const list = await busService.getMyBuses();
      setBuses(list || []);
    } catch (err) {
      setError(extractErrorMessage(err));
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    load();
  }, [load]);

  const handleSaveEdit = async (e) => {
    e.preventDefault();
    setActionBusy(true);
    setError(null);
    try {
      await busService.updateBus(editingBus.id, editForm);
      setEditingBus(null);
      await load();
    } catch (err) {
      setError(extractErrorMessage(err));
    } finally {
      setActionBusy(false);
    }
  };

  const handleDelete = async () => {
    if (!deleteTarget || actionBusy) return;
    const deletedId = deleteTarget.id;
    setActionBusy(true);
    setError(null);
    try {
      await busService.deleteBus(deletedId);
      setBuses((prev) => prev.filter((b) => b.id !== deletedId));
      setDeleteTarget(null);
      await load();
    } catch (err) {
      setError(extractErrorMessage(err));
      setDeleteTarget(null);
    } finally {
      setActionBusy(false);
    }
  };

  const hasActiveBus = buses.length >= 1;

  return (
    <div className="space-y-6">
      <div className="flex flex-wrap items-center justify-between gap-4">
        <div>
          <h1 className="text-2xl font-semibold text-[#0F172A]">My Buses</h1>
          <p className="text-sm text-[#64748B]">
            Register and manage your bus (1 active bus per driver). Vehicles in an active trip are locked from editing.
          </p>
        </div>
        {hasActiveBus ? (
          <button
            type="button"
            disabled
            title="Only 1 bus allowed at a time. Delete your current bus to add a new one."
            className="inline-flex items-center gap-2 px-4 h-11 rounded-lg bg-[#F5A623] text-white text-sm font-semibold opacity-50 cursor-not-allowed"
          >
            <Plus className="w-4 h-4" />
            Add Bus
          </button>
        ) : (
          <Link
            to="/driver/buses/new"
            className="inline-flex items-center gap-2 px-4 h-11 rounded-lg bg-[#F5A623] hover:bg-[#E09416] text-white text-sm font-semibold"
          >
            <Plus className="w-4 h-4" />
            Add Bus
          </Link>
        )}
      </div>

      {hasActiveBus && (
        <div
          role="status"
          className="bg-amber-50 border border-amber-200 text-amber-900 rounded-xl px-4 py-2.5 text-sm"
        >
          You can register 1 bus at a time. Edit your current bus or delete it to add a different one.
        </div>
      )}

      {error && (
        <div className="p-3.5 rounded-xl bg-red-50 border border-red-200 text-sm text-[#DC2626]">{error}</div>
      )}

      {editingBus && (
        <form onSubmit={handleSaveEdit} className="bg-white border border-[#F5A623] rounded-xl p-5 space-y-4">
          <h2 className="text-base font-semibold text-[#0F172A]">Edit Bus: {editingBus.registrationNumber}</h2>
          <div className="grid grid-cols-1 sm:grid-cols-2 gap-4">
            <div>
              <label className="block text-sm font-medium text-[#0F172A] mb-1">Bus Name</label>
              <input
                type="text"
                required
                value={editForm.busName}
                onChange={(e) => setEditForm((f) => ({ ...f, busName: e.target.value }))}
                className="w-full h-11 px-3 rounded-lg border border-[#CBD5E1] text-sm"
              />
            </div>
            <div>
              <label className="block text-sm font-medium text-[#0F172A] mb-1">Registration Number</label>
              <input
                type="text"
                required
                value={editForm.registrationNumber}
                onChange={(e) => setEditForm((f) => ({ ...f, registrationNumber: e.target.value }))}
                className="w-full h-11 px-3 rounded-lg border border-[#CBD5E1] text-sm uppercase"
              />
            </div>
          </div>
          <div className="flex gap-3">
            <button
              type="submit"
              disabled={actionBusy}
              className="px-4 h-10 rounded-lg bg-[#F5A623] text-white text-sm font-semibold cursor-pointer"
            >
              {actionBusy ? 'Saving...' : 'Save Changes'}
            </button>
            <button
              type="button"
              onClick={() => setEditingBus(null)}
              className="px-4 h-10 rounded-lg border border-[#CBD5E1] text-sm font-semibold cursor-pointer"
            >
              Cancel
            </button>
          </div>
        </form>
      )}

      {loading ? (
        <div className="grid grid-cols-1 md:grid-cols-2 gap-4">
          <SkeletonCard />
          <SkeletonCard />
        </div>
      ) : buses.length === 0 ? (
        <div className="bg-white border border-[#E2E8F0] rounded-xl p-10 text-center space-y-3">
          <Bus className="w-10 h-10 text-[#94A3B8] mx-auto" />
          <h2 className="text-lg font-semibold text-[#0F172A]">No Buses Registered</h2>
          <p className="text-sm text-[#64748B]">Add your first bus using its Indian vehicle registration number.</p>
          <Link
            to="/driver/buses/new"
            className="inline-flex items-center gap-2 px-5 h-11 rounded-lg bg-[#F5A623] text-white text-sm font-semibold"
          >
            <Plus className="w-4 h-4" />
            Register Bus
          </Link>
        </div>
      ) : (
        <div className="grid grid-cols-1 md:grid-cols-2 lg:grid-cols-3 gap-4">
          {buses.map((bus) => (
            <div key={bus.id} className="bg-white border border-[#E2E8F0] rounded-xl p-5 space-y-4">
              <div className="flex items-start justify-between gap-3">
                <div className="min-w-0">
                  <h3 className="text-base font-semibold text-[#0F172A] break-words">{bus.busName}</h3>
                  <p className="text-sm font-mono text-[#D97706] font-semibold mt-0.5">{bus.registrationNumber}</p>
                </div>
                {bus.inActiveTrip ? (
                  <StatusBadge status="ACTIVE" label="In Active Trip" />
                ) : (
                  <StatusBadge status={bus.ownershipVerificationStatus} />
                )}
              </div>

              <div className="text-xs text-[#64748B] space-y-1">
                <p>Driver: {bus.driverName}</p>
                <p>Format validated only; ownership verification requires external registry integration.</p>
              </div>

              <div className="flex items-center gap-2 pt-2 border-t border-[#F1F5F9]">
                <button
                  type="button"
                  disabled={bus.inActiveTrip}
                  onClick={() => {
                    setEditingBus(bus);
                    setEditForm({ busName: bus.busName, registrationNumber: bus.registrationNumber });
                  }}
                  className="flex-1 h-10 rounded-lg border border-[#CBD5E1] text-xs font-semibold text-[#0F172A] hover:bg-slate-50 inline-flex items-center justify-center gap-1.5 disabled:opacity-50 cursor-pointer"
                >
                  <Pencil className="w-3.5 h-3.5" />
                  Edit
                </button>
                <button
                  type="button"
                  disabled={bus.inActiveTrip}
                  onClick={() => setDeleteTarget(bus)}
                  className="flex-1 h-10 rounded-lg border border-red-200 text-xs font-semibold text-[#DC2626] hover:bg-red-50 inline-flex items-center justify-center gap-1.5 disabled:opacity-50 cursor-pointer"
                >
                  <Trash2 className="w-3.5 h-3.5" />
                  Delete
                </button>
              </div>
            </div>
          ))}
        </div>
      )}

      <ConfirmModal
        open={Boolean(deleteTarget)}
        title="Delete Bus"
        message={`Remove ${deleteTarget?.busName} (${deleteTarget?.registrationNumber}) from your fleet? Past trip history will remain preserved.`}
        confirmLabel="Delete Bus"
        danger
        loading={actionBusy}
        onConfirm={handleDelete}
        onCancel={() => setDeleteTarget(null)}
      />
    </div>
  );
}
