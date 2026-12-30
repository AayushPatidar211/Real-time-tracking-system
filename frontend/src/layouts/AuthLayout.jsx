import { Link, Outlet } from 'react-router-dom';
import { BrandLogo } from '../components/common/BrandLogo';

export function AuthLayout() {
  return (
    <div className="min-h-screen bg-[#F8F9FB] flex flex-col">
      <header className="bg-white border-b border-[#ECEEF2]">
        <div className="max-w-5xl mx-auto px-4 h-16 flex items-center justify-between">
          <Link to="/" className="flex items-center gap-2.5 text-[#111827] font-extrabold tracking-tight">
            <BrandLogo className="w-10 h-10 border border-[#ECEEF2]" />
            <span className="text-base sm:text-lg font-extrabold tracking-tight text-[#111827]">YATRIO</span>
          </Link>
          <Link to="/" className="text-sm font-medium text-[#D97706] hover:text-[#B45309]">
            Back to Home
          </Link>
        </div>
      </header>

      <main className="flex-1 flex items-center justify-center p-4 sm:p-6">
        <div className="w-full max-w-md bg-white border border-[#ECEEF2] rounded-2xl p-6 sm:p-8 shadow-xs">
          <Outlet />
        </div>
      </main>
    </div>
  );
}
