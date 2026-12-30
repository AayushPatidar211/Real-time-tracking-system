export function BrandLogo({ className = 'w-9 h-9', alt = 'YATRIO logo' }) {
  return (
    <span
      className={`inline-flex items-center justify-center rounded-full bg-white overflow-hidden shrink-0 ${className}`}
    >
      <img
        src="/logo.png"
        alt={alt}
        className="w-full h-full object-contain scale-[1.28]"
      />
    </span>
  );
}
