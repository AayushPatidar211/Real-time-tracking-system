import { AlertTriangle, RotateCcw } from 'lucide-react';
import { Component } from 'react';

/**
 * Top-level React Error Boundary matching the YATRIO light/amber theme
 * so unexpected render errors show a recovery card instead of a blank screen.
 */
export class ErrorBoundary extends Component {
  constructor(props) {
    super(props);
    this.state = { hasError: false, errorMessage: '' };
  }

  static getDerivedStateFromError(error) {
    return {
      hasError: true,
      errorMessage: error?.message || 'An unexpected rendering error occurred.',
    };
  }

  componentDidCatch(error, errorInfo) {
    console.error('Unhandled React render error caught by ErrorBoundary:', error, errorInfo);
  }

  handleReload = () => {
    if (typeof window !== 'undefined') {
      window.location.reload();
    }
  };

  render() {
    if (this.state.hasError) {
      return (
        <div className="min-h-screen bg-[#F8F9FB] flex items-center justify-center p-4">
          <div className="w-full max-w-md bg-white border border-[#ECEEF2] rounded-2xl shadow-xs p-8 text-center">
            <div className="w-12 h-12 rounded-full bg-amber-50 border border-amber-200/80 text-[#D97706] flex items-center justify-center mx-auto mb-4">
              <AlertTriangle className="w-6 h-6" />
            </div>
            <h1 className="text-lg font-semibold text-[#111827]">Something went wrong</h1>
            <p className="text-sm text-[#64748B] mt-2">
              {this.state.errorMessage}
            </p>
            <button
              type="button"
              onClick={this.handleReload}
              className="mt-6 inline-flex items-center justify-center gap-2 px-5 h-10 rounded-full bg-[#F5A623] hover:bg-[#E09416] text-white text-sm font-semibold shadow-xs transition-colors cursor-pointer"
            >
              <RotateCcw className="w-4 h-4" />
              <span>Reload Page</span>
            </button>
          </div>
        </div>
      );
    }

    return this.props.children;
  }
}
