import { BusFront } from 'lucide-react';
import { Link, Outlet } from 'react-router-dom';

export function AuthLayout() {
  return (
    <div className="min-h-screen bg-[#F5F7FA] flex flex-col">
      <header className="bg-white border-b border-[#E2E8F0]">
        <div className="max-w-5xl mx-auto px-4 h-16 flex items-center justify-between">
          <Link to="/" className="flex items-center gap-2.5 text-[#0F172A] font-semibold">
            <span className="w-9 h-9 rounded-lg bg-[#1677FF] text-white flex items-center justify-center">
              <BusFront className="w-5 h-5" />
            </span>
            <span className="text-base sm:text-lg">TransitTrack</span>
          </Link>
          <Link to="/" className="text-sm font-medium text-[#1677FF] hover:text-[#0958D9]">
            Back to Home
          </Link>
        </div>
      </header>

      <main className="flex-1 flex items-center justify-center p-4 sm:p-6">
        <div className="w-full max-w-md bg-white border border-[#E2E8F0] rounded-xl p-6 sm:p-8 shadow-xs">
          <Outlet />
        </div>
      </main>
    </div>
  );
}
