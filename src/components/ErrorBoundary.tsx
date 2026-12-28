import React from 'react';
import { AlertTriangle, RefreshCw } from 'lucide-react';

interface State {
  error: Error | null;
}

export class ErrorBoundary extends React.Component<{ children: React.ReactNode }, State> {
  state: State = { error: null };

  static getDerivedStateFromError(error: Error): State {
    return { error };
  }

  componentDidCatch(error: Error) {
    console.error('NOIR UI ErrorBoundary caught:', error);
  }

  render() {
    if (!this.state.error) return this.props.children;

    let displayMessage = this.state.error.message;
    try {
      const parsed = JSON.parse(this.state.error.message) as {
        error?: string;
        operationType?: string;
        path?: string | null;
      };
      if (parsed.error && parsed.operationType) {
        displayMessage = `Cloud sync ${parsed.operationType} failed${
          parsed.path ? ` on ${parsed.path}` : ''
        }: ${parsed.error}`;
      }
    } catch {
      // plain error message
    }

    return (
      <div className="min-h-screen bg-black text-white flex items-center justify-center p-6">
        <div className="max-w-md w-full rounded-2xl bg-[#0B0B0D] border border-[#26262B] p-6 text-center space-y-4">
          <div className="w-12 h-12 rounded-2xl bg-rose-500/15 border border-rose-500/30 flex items-center justify-center mx-auto text-rose-400">
            <AlertTriangle className="w-6 h-6" />
          </div>
          <div>
            <h1 className="font-display text-lg font-bold text-white">Something went wrong</h1>
            <p className="text-xs text-zinc-400 mt-2 leading-relaxed break-words">{displayMessage}</p>
          </div>
          <button
            type="button"
            onClick={() => {
              this.setState({ error: null });
              window.location.reload();
            }}
            className="inline-flex items-center gap-2 px-4 py-2 rounded-xl bg-[var(--vanta-accent,#FF334B)] text-white text-xs font-semibold cursor-pointer"
          >
            <RefreshCw className="w-3.5 h-3.5" />
            Reload NOIR
          </button>
        </div>
      </div>
    );
  }
}
