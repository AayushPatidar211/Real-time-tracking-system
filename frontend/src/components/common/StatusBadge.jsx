const STYLES = {
  LIVE: 'bg-emerald-50 text-[#16A34A] border-emerald-200',
  ACTIVE: 'bg-[#EAF2FF] text-[#1677FF] border-blue-200',
  ON_ROUTE: 'bg-emerald-50 text-[#16A34A] border-emerald-200',
  ACKNOWLEDGED: 'bg-emerald-50 text-[#16A34A] border-emerald-200',
  ELIGIBLE: 'bg-emerald-50 text-[#16A34A] border-emerald-200',
  DELAYED: 'bg-amber-50 text-amber-700 border-amber-200',
  SLIGHT_DEVIATION: 'bg-amber-50 text-amber-700 border-amber-200',
  PENDING: 'bg-amber-50 text-amber-700 border-amber-200',
  CONFIRMATION_REQUIRED: 'bg-amber-50 text-amber-700 border-amber-200',
  UNAVAILABLE: 'bg-red-50 text-[#DC2626] border-red-200',
  OFF_ROUTE: 'bg-red-50 text-[#DC2626] border-red-200',
  REVERSING: 'bg-red-50 text-[#DC2626] border-red-200',
  INTERRUPTED: 'bg-red-50 text-[#DC2626] border-red-200',
  DECLINED: 'bg-red-50 text-[#DC2626] border-red-200',
  COMPLETED: 'bg-slate-100 text-slate-700 border-slate-200',
  STOPPED: 'bg-slate-100 text-slate-700 border-slate-200',
  CANCELLED: 'bg-slate-100 text-slate-600 border-slate-200',
  EXPIRED: 'bg-slate-100 text-slate-600 border-slate-200',
  BUS_TRIP_ENDED: 'bg-slate-100 text-slate-700 border-slate-200',
  TRACKING_UNAVAILABLE: 'bg-red-50 text-[#DC2626] border-red-200',
  TRACKING: 'bg-[#EAF2FF] text-[#1677FF] border-blue-200',
  UNVERIFIED: 'bg-slate-100 text-slate-600 border-slate-200',
  OWNERSHIP_UNVERIFIED: 'bg-amber-50 text-amber-700 border-amber-200',
  MOBILE_VERIFIED: 'bg-emerald-50 text-[#16A34A] border-emerald-200',
};

const LABELS = {
  ON_ROUTE: 'On Route',
  SLIGHT_DEVIATION: 'Slight Deviation',
  OFF_ROUTE: 'Off Route',
  REVERSING: 'Reversing',
  OWNERSHIP_UNVERIFIED: 'Ownership Unverified',
  CONFIRMATION_REQUIRED: 'Driver Confirmation Needed',
  BUS_TRIP_ENDED: 'Bus Trip Ended',
  TRACKING_UNAVAILABLE: 'Tracking Unavailable',
};

export function StatusBadge({ status, label }) {
  const key = status || 'COMPLETED';
  const cls = STYLES[key] || 'bg-slate-100 text-slate-700 border-slate-200';
  const text = label || LABELS[key] || key.replace(/_/g, ' ');
  return (
    <span className={`inline-flex items-center gap-1.5 px-2.5 py-0.5 rounded-full text-xs font-semibold border ${cls}`}>
      {(key === 'LIVE' || key === 'TRACKING') && (
        <span className="w-1.5 h-1.5 rounded-full bg-current" aria-hidden="true" />
      )}
      {text}
    </span>
  );
}
