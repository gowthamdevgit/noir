import React, { useState } from 'react';
import { ArrowLeft, CheckCircle2, Mail, ShieldCheck, User } from 'lucide-react';
import { useApp } from '@/state/AppContext';
import { useFirebase } from '@/firebase/FirebaseContext';

type AuthMode = 'login' | 'register' | 'forgot';

export const AuthScreen: React.FC = () => {
  const { goBack, navigate, showToast } = useApp();
  const { signInGoogle, signInEmail, signUpEmail, sendReset, user, isEmailVerified } = useFirebase();

  const [mode, setMode] = useState<AuthMode>('login');
  const [displayName, setDisplayName] = useState('');
  const [email, setEmail] = useState('');
  const [password, setPassword] = useState('');
  const [busy, setBusy] = useState(false);
  const [feedback, setFeedback] = useState<{ tone: 'error' | 'success'; text: string } | null>(null);

  const handleGoogle = async () => {
    setBusy(true);
    setFeedback(null);
    const res = await signInGoogle();
    setBusy(false);
    if (res.ok) {
      showToast('Signed in with Google', 'success');
      navigate('cloudSync', { resetStack: false });
    } else if (res.message) {
      setFeedback({ tone: 'error', text: res.message });
    }
  };

  const handleSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    setFeedback(null);
    setBusy(true);
    if (mode === 'login') {
      const res = await signInEmail(email, password);
      setBusy(false);
      if (res.ok) {
        showToast('Signed in successfully', 'success');
        navigate('cloudSync');
      } else {
        setFeedback({ tone: 'error', text: res.message || 'Sign in failed.' });
      }
      return;
    }
    if (mode === 'register') {
      const res = await signUpEmail(email, password, displayName);
      setBusy(false);
      if (res.ok) {
        setFeedback({ tone: 'success', text: res.message || 'Account created.' });
        showToast('Verification email sent', 'success');
      } else {
        setFeedback({ tone: 'error', text: res.message || 'Registration failed.' });
      }
      return;
    }
    const res = await sendReset(email);
    setBusy(false);
    if (res.ok) {
      setFeedback({ tone: 'success', text: res.message || 'Password reset sent.' });
    } else {
      setFeedback({ tone: 'error', text: res.message || 'Could not send reset email.' });
    }
  };

  return (
    <div className="min-h-screen bg-black text-white flex flex-col">
      <header className="px-4 md:px-6 h-16 flex items-center justify-between border-b border-white/5 bg-black/90 backdrop-blur-xl">
        <button
          type="button"
          onClick={goBack}
          aria-label="Back"
          className="p-2 rounded-xl text-zinc-400 hover:text-white hover:bg-white/10 transition cursor-pointer"
        >
          <ArrowLeft className="w-5 h-5" />
        </button>
        <span className="font-display text-sm font-semibold tracking-wider text-zinc-300 uppercase">
          NOIR Account
        </span>
        <div className="w-9" />
      </header>

      <main className="flex-1 flex items-center justify-center px-4 py-10">
        <div className="w-full max-w-md rounded-2xl bg-[#0B0B0D] border border-[#26262B] p-6 sm:p-8 shadow-2xl space-y-6">
          {/* Brand mark */}
          <div className="text-center space-y-2">
            <div className="w-14 h-14 rounded-2xl bg-[#131316] border border-[#26262B] flex items-center justify-center mx-auto overflow-hidden">
              <img src="/ic_noir_logo.png" alt="NOIR" className="w-10 h-10 object-contain" />
            </div>
            <h1 className="font-display text-2xl font-bold text-white tracking-tight">
              {mode === 'login'
                ? 'Sync Across Devices'
                : mode === 'register'
                ? 'Create NOIR Account'
                : 'Reset Password'}
            </h1>
            <p className="text-xs text-zinc-400 leading-relaxed">
              Keep your Continue Watching, profiles, favorites, add-ons, and audio sync offsets backed up in real time.
            </p>
          </div>

          {user && (
            <div className="p-3.5 rounded-xl bg-emerald-500/10 border border-emerald-500/30 flex items-center justify-between gap-3">
              <div className="flex items-center gap-2.5 min-w-0">
                <CheckCircle2 className="w-4 h-4 text-emerald-400 shrink-0" />
                <div className="min-w-0">
                  <p className="text-xs font-medium text-emerald-200 truncate">
                    Signed in as {user.displayName || user.email}
                  </p>
                  <p className="text-[11px] text-emerald-300/70">
                    {isEmailVerified ? 'Cloud sync ready' : 'Email verification pending'}
                  </p>
                </div>
              </div>
              <button
                type="button"
                onClick={() => navigate('cloudSync')}
                className="px-3 py-1.5 rounded-lg bg-emerald-500/20 text-emerald-100 text-xs font-semibold cursor-pointer shrink-0"
              >
                Open Sync
              </button>
            </div>
          )}

          {/* Google Sign-In */}
          <button
            type="button"
            disabled={busy}
            onClick={handleGoogle}
            className="w-full h-11 rounded-xl bg-white text-black font-semibold text-sm flex items-center justify-center gap-2.5 hover:bg-zinc-200 transition disabled:opacity-50 cursor-pointer"
          >
            <svg className="w-4 h-4" viewBox="0 0 24 24" aria-hidden="true">
              <path
                fill="#EA4335"
                d="M12 10.2v3.9h5.5c-.2 1.3-1.5 3.9-5.5 3.9-3.3 0-6-2.7-6-6s2.7-6 6-6c1.9 0 3.2.8 3.9 1.5l2.7-2.6C16.9 3.3 14.7 2.4 12 2.4 6.7 2.4 2.4 6.7 2.4 12s4.3 9.6 9.6 9.6c5.5 0 9.2-3.9 9.2-9.4 0-.6-.1-1.1-.2-1.6H12z"
              />
            </svg>
            Continue with Google
          </button>

          <div className="flex items-center gap-3 text-[11px] text-zinc-500 uppercase tracking-wider">
            <div className="flex-1 h-px bg-[#26262B]" />
            or email
            <div className="flex-1 h-px bg-[#26262B]" />
          </div>

          {/* Email/Password Tabs */}
          <div className="grid grid-cols-2 gap-1 p-1 rounded-xl bg-[#131316] border border-[#26262B]">
            <button
              type="button"
              onClick={() => {
                setMode('login');
                setFeedback(null);
              }}
              className={`h-8 rounded-lg text-xs font-semibold transition cursor-pointer ${
                mode === 'login' ? 'bg-[#1f1f26] text-white' : 'text-zinc-400 hover:text-white'
              }`}
            >
              Sign In
            </button>
            <button
              type="button"
              onClick={() => {
                setMode('register');
                setFeedback(null);
              }}
              className={`h-8 rounded-lg text-xs font-semibold transition cursor-pointer ${
                mode === 'register' ? 'bg-[#1f1f26] text-white' : 'text-zinc-400 hover:text-white'
              }`}
            >
              Create Account
            </button>
          </div>

          <form onSubmit={handleSubmit} className="space-y-3.5">
            {mode === 'register' && (
              <div>
                <label className="block text-xs text-zinc-400 mb-1.5">Display Name</label>
                <div className="relative">
                  <User className="w-4 h-4 text-zinc-500 absolute left-3 top-3" />
                  <input
                    type="text"
                    required
                    maxLength={80}
                    value={displayName}
                    onChange={(e) => setDisplayName(e.target.value)}
                    placeholder="Your name"
                    className="w-full h-10 pl-9 pr-3 rounded-xl bg-[#131316] border border-[#26262B] text-sm text-white focus:border-[var(--vanta-accent)] focus:outline-none"
                  />
                </div>
              </div>
            )}

            <div>
              <label className="block text-xs text-zinc-400 mb-1.5">Email Address</label>
              <div className="relative">
                <Mail className="w-4 h-4 text-zinc-500 absolute left-3 top-3" />
                <input
                  type="email"
                  required
                  value={email}
                  onChange={(e) => setEmail(e.target.value)}
                  placeholder="you@example.com"
                  className="w-full h-10 pl-9 pr-3 rounded-xl bg-[#131316] border border-[#26262B] text-sm text-white focus:border-[var(--vanta-accent)] focus:outline-none"
                />
              </div>
            </div>

            {mode !== 'forgot' && (
              <div>
                <label className="block text-xs text-zinc-400 mb-1.5">Password</label>
                <input
                  type="password"
                  required
                  minLength={6}
                  value={password}
                  onChange={(e) => setPassword(e.target.value)}
                  placeholder="At least 6 characters"
                  className="w-full h-10 px-3 rounded-xl bg-[#131316] border border-[#26262B] text-sm text-white focus:border-[var(--vanta-accent)] focus:outline-none"
                />
              </div>
            )}

            {feedback && (
              <p
                className={`text-xs rounded-xl px-3 py-2 border leading-relaxed ${
                  feedback.tone === 'error'
                    ? 'bg-rose-500/10 border-rose-500/30 text-rose-200'
                    : 'bg-emerald-500/10 border-emerald-500/30 text-emerald-200'
                }`}
              >
                {feedback.text}
              </p>
            )}

            <button
              type="submit"
              disabled={busy}
              className="w-full h-10 rounded-xl bg-[var(--vanta-accent)] text-white text-sm font-semibold hover:brightness-110 transition disabled:opacity-50 cursor-pointer"
            >
              {busy
                ? 'Please wait…'
                : mode === 'login'
                ? 'Sign In'
                : mode === 'register'
                ? 'Create Account'
                : 'Send Reset Link'}
            </button>

            <div className="flex items-center justify-between text-xs text-zinc-400 pt-1">
              {mode === 'login' ? (
                <button
                  type="button"
                  onClick={() => {
                    setMode('forgot');
                    setFeedback(null);
                  }}
                  className="hover:text-white cursor-pointer"
                >
                  Forgot password?
                </button>
              ) : (
                <button
                  type="button"
                  onClick={() => {
                    setMode('login');
                    setFeedback(null);
                  }}
                  className="hover:text-white cursor-pointer"
                >
                  Back to sign in
                </button>
              )}

              <button
                type="button"
                onClick={() => navigate('home', { resetStack: true })}
                className="text-zinc-300 hover:text-white cursor-pointer font-medium"
              >
                Continue as Guest
              </button>
            </div>
          </form>

          <div className="pt-2 border-t border-[#1f1f24] flex items-center gap-2 text-[11px] text-zinc-500">
            <ShieldCheck className="w-4 h-4 text-emerald-400 shrink-0" />
            <span>
              Your library stays isolated to your account. Guest mode keeps everything local on this device.
            </span>
          </div>
        </div>
      </main>
    </div>
  );
};
