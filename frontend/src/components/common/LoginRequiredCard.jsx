import { LogIn } from 'lucide-react';
import { useLocation, useNavigate } from 'react-router-dom';

export function LoginRequiredCard({
  icon: Icon,
  title,
  description,
  ctaLabel = 'Login / Sign Up',
  redirectPath,
}) {
  const navigate = useNavigate();
  const location = useLocation();
  const targetRedirect = redirectPath || `${location.pathname}${location.search}`;

  return (
    <div className="w-full bg-white border border-slate-200/80 rounded-2xl shadow-xs py-16 px-6 text-center">
      <div className="w-12 h-12 rounded-full bg-amber-50 text-amber-600 flex items-center justify-center mx-auto mb-4">
        {Icon && <Icon className="w-6 h-6" />}
      </div>
      <h2 className="text-lg font-semibold text-slate-900">{title}</h2>
      <p className="text-sm text-slate-500 max-w-md mx-auto mt-2 mb-6 leading-relaxed">{description}</p>
      <button
        type="button"
        onClick={() => navigate('/passenger/login', { state: { from: targetRedirect } })}
        className="bg-amber-500 hover:bg-amber-600 text-white font-medium px-5 py-2.5 rounded-xl inline-flex items-center gap-2 shadow-xs transition-colors cursor-pointer"
      >
        <LogIn className="w-4 h-4" />
        <span>{ctaLabel}</span>
      </button>
    </div>
  );
}
