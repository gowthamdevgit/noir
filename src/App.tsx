import React from 'react';
import { AppProvider, useApp } from '@/state/AppContext';
import { FloatingBottomNavBar } from '@/components/VantaComponents';
import { StreamSelectionSheet } from '@/components/StreamSelectionSheet';
import { HomeScreen } from '@/screens/HomeScreen';
import { ExploreScreen } from '@/screens/ExploreScreen';
import { LiveHubScreen } from '@/screens/LiveHubScreen';
import { LibraryScreen } from '@/screens/LibraryScreen';
import { ProfileScreen } from '@/screens/ProfileScreen';
import { AnimeScreen } from '@/screens/AnimeScreen';
import { DetailsScreen } from '@/screens/DetailsScreen';
import { PlayerScreen } from '@/screens/PlayerScreen';
import { SettingsScreen } from '@/screens/SettingsScreen';
import { ExtensionsScreen } from '@/screens/ExtensionsScreen';
import { IntegrationsScreen } from '@/screens/IntegrationsScreen';
import { AuthScreen } from '@/screens/AuthScreen';
import { ProfileSelectionScreen } from '@/screens/ProfileSelectionScreen';
import { CloudSyncScreen } from '@/screens/CloudSyncScreen';
import { useFirebase } from '@/firebase/FirebaseContext';

const TOP_LEVEL_ROUTES = new Set(['home', 'explore', 'live', 'library', 'profile']);

const AppShell: React.FC = () => {
  const { route, navigate, toast, dismissToast } = useApp();
  const { remoteConfig } = useFirebase();

  const renderScreen = () => {
    switch (route) {
      case 'home':
        return <HomeScreen />;
      case 'explore':
        return <ExploreScreen />;
      case 'live':
        return <LiveHubScreen />;
      case 'library':
        return <LibraryScreen />;
      case 'profile':
        return <ProfileScreen />;
      case 'anime':
        return <AnimeScreen />;
      case 'details':
        return <DetailsScreen />;
      case 'player':
        return <PlayerScreen />;
      case 'settings':
        return <SettingsScreen />;
      case 'extensions':
        return <ExtensionsScreen />;
      case 'integrations':
        return <IntegrationsScreen />;
      case 'auth':
        return <AuthScreen />;
      case 'profiles':
        return <ProfileSelectionScreen />;
      case 'cloudSync':
        return <CloudSyncScreen />;
      default:
        return <HomeScreen />;
    }
  };

  return (
    <div className="min-h-screen bg-black text-white">
      {route !== 'player' && remoteConfig.maintenanceEnabled && remoteConfig.maintenanceMessage && (
        <div className="bg-amber-500/15 border-b border-amber-500/30 text-amber-200 text-xs text-center px-4 py-2">
          {remoteConfig.maintenanceMessage}
        </div>
      )}
      {route !== 'player' && !remoteConfig.maintenanceEnabled && remoteConfig.announcementEnabled && remoteConfig.announcementMessage && (
        <div className="bg-[var(--vanta-accent-soft)] border-b border-[var(--vanta-accent)]/30 text-zinc-100 text-xs text-center px-4 py-2">
          {remoteConfig.announcementMessage}
        </div>
      )}

      {renderScreen()}

      {TOP_LEVEL_ROUTES.has(route) && (
        <FloatingBottomNavBar
          activeRoute={route}
          onSelect={(next) => navigate(next, { resetStack: true })}
        />
      )}

      <StreamSelectionSheet />

      {toast && (
        <div
          onClick={dismissToast}
          role="status"
          className={`fixed bottom-24 left-1/2 -translate-x-1/2 z-[60] max-w-[90vw] px-4 py-2.5 rounded-xl border text-xs font-medium shadow-2xl cursor-pointer backdrop-blur-xl transition-all ${
            toast.tone === 'success'
              ? 'bg-[#0B1710]/95 border-emerald-500/40 text-emerald-200'
              : toast.tone === 'error'
              ? 'bg-[#1A0D10]/95 border-rose-500/40 text-rose-200'
              : 'bg-[#131316]/95 border-[#26262B] text-white'
          }`}
        >
          {toast.message}
        </div>
      )}
    </div>
  );
};

export default function App() {
  return (
    <AppProvider>
      <AppShell />
    </AppProvider>
  );
}
