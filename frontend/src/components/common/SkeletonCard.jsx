export function SkeletonCard({ lines = 3 }) {
  return (
    <div className="bg-white border border-[#E2E8F0] rounded-xl p-5 animate-pulse space-y-3">
      <div className="h-4 bg-slate-200 rounded w-1/3" />
      {Array.from({ length: lines }).map((_, idx) => (
        <div key={idx} className="h-3 bg-slate-100 rounded w-full" />
      ))}
    </div>
  );
}
