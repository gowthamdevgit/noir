import React, { useMemo, useState } from 'react';
import {
  AlertTriangle,
  ArrowDown,
  ArrowLeft,
  ArrowUp,
  CheckCircle2,
  ExternalLink,
  Loader2,
  Plus,
  RefreshCw,
  ShieldAlert,
  Trash2,
  Upload,
} from 'lucide-react';
import {
  ExtensionInstallPreview,
  ExtensionKind,
  ExtensionStatus,
  ExtensionTab,
} from '@/models/types';
import { DISCOVER_EXTENSIONS, inspectExtensionUrl } from '@/core/apiClients';
import { TimeFormatters } from '@/core/timeFormatters';
import { useApp } from '@/state/AppContext';
import { MediaBadge, NoirModal, NoirSwitch, VantaEmptyState } from '@/components/VantaComponents';

const TABS = Object.values(ExtensionTab);

export const ExtensionsScreen: React.FC = () => {
  const {
    extensions,
    errorLogs,
    settings,
    goBack,
    installExtension,
    toggleExtension,
    moveExtensionPriority,
    refreshExtension,
    refreshAllExtensions,
    removeExtension,
    clearErrorLogs,
    importExtensionConfigJson,
    exportExtensionConfigJson,
    showToast,
  } = useApp();

  const [tab, setTab] = useState<ExtensionTab>(ExtensionTab.INSTALLED);
  const [showAdd, setShowAdd] = useState(false);
  const [showImport, setShowImport] = useState(false);
  const [showLogs, setShowLogs] = useState(false);
  const [urlInput, setUrlInput] = useState('');
  const [importJson, setImportJson] = useState('');
  const [inspecting, setInspecting] = useState(false);
  const [inspectErr, setInspectErr] = useState<string | null>(null);
  const [preview, setPreview] = useState<ExtensionInstallPreview | null>(null);
  const [refreshingAll, setRefreshingAll] = useState(false);

  const filteredExtensions = useMemo(() => {
    const sorted = [...extensions].sort((a, b) => b.priority - a.priority);
    switch (tab) {
      case ExtensionTab.NUVIO_PLUGINS:
        return sorted.filter((e) => e.kind === ExtensionKind.NUVIO_REPO || e.kind === ExtensionKind.NUVIO_PROVIDER || e.kind === ExtensionKind.SKYS_REPO);
      case ExtensionTab.STREMIO_ADDONS:
        return sorted.filter((e) => e.kind === ExtensionKind.STREMIO_ADDON);
      case ExtensionTab.CLOUDSTREAM:
        return sorted.filter((e) => e.kind === ExtensionKind.CLOUDSTREAM_COMPAT);
      case ExtensionTab.SPORTS:
        return sorted.filter((e) => e.kind === ExtensionKind.SPORTS_ADDON || e.supportedTypes.includes('sports'));
      case ExtensionTab.LIVE_TV:
        return sorted.filter((e) => e.kind === ExtensionKind.M3U_PLAYLIST || e.kind === ExtensionKind.XMLTV_EPG);
      case ExtensionTab.SUBTITLES:
        return sorted.filter((e) => e.kind === ExtensionKind.SUBTITLE_ADDON || e.supportedResources.includes('subtitles'));
      case ExtensionTab.UPDATES:
        return sorted.filter((e) => Boolean(e.availableUpdateVersion));
      default:
        return sorted;
    }
  }, [extensions, tab]);

  const handleInspect = async (rawUrl: string) => {
    setInspecting(true);
    setInspectErr(null);
    try {
      const p = await inspectExtensionUrl(
        rawUrl,
        extensions.map((e) => e.sourceUrl),
        extensions.map((e) => e.id),
        settings.allowLocalNetworkServers
      );
      setPreview(p);
      setShowAdd(false);
    } catch (err) {
      setInspectErr(err instanceof Error ? err.message : 'Failed to inspect URL');
    } finally {
      setInspecting(false);
    }
  };

  const handleRefreshAll = async () => {
    setRefreshingAll(true);
    try {
      await refreshAllExtensions();
    } finally {
      setRefreshingAll(false);
    }
  };

  const handleImportJson = async () => {
    const res = await importExtensionConfigJson(importJson);
    showToast(res.message, res.ok ? 'success' : 'error');
    if (res.ok) {
      setImportJson('');
      setShowImport(false);
    }
  };

  const statusTone = (status: ExtensionStatus) => {
    if (status === ExtensionStatus.HEALTHY) return 'success';
    if (status === ExtensionStatus.UNAVAILABLE || status === ExtensionStatus.UNSUPPORTED) return 'warning';
    return 'muted';
  };

  return (
    <div className="min-h-screen bg-black pb-20">
      <header className="sticky top-0 z-30 bg-black/90 backdrop-blur-xl border-b border-white/5 px-4 md:px-6 pt-4 pb-3 space-y-3">
        <div className="flex items-center justify-between gap-2">
          <div className="flex items-center gap-2.5 min-w-0">
            <button
              type="button"
              onClick={goBack}
              aria-label="Back"
              className="p-2 rounded-xl text-zinc-400 hover:text-white hover:bg-white/10 transition cursor-pointer"
            >
              <ArrowLeft className="w-5 h-5" />
            </button>
            <h1 className="font-display text-lg font-bold text-white truncate">Extensions</h1>
          </div>
          <div className="flex items-center gap-1.5 shrink-0">
            <button
              type="button"
              onClick={() => setShowLogs(true)}
              className="px-2.5 py-1.5 rounded-xl bg-[#131316] border border-[#26262B] text-xs text-zinc-300 hover:text-white cursor-pointer"
            >
              Logs ({errorLogs.length})
            </button>
            <button
              type="button"
              onClick={() => setShowImport(true)}
              title="Import config JSON"
              className="p-2 rounded-xl bg-[#131316] border border-[#26262B] text-zinc-300 hover:text-white cursor-pointer"
            >
              <Upload className="w-4 h-4" />
            </button>
            <button
              type="button"
              onClick={handleRefreshAll}
              disabled={refreshingAll}
              title="Refresh all"
              className="p-2 rounded-xl bg-[#131316] border border-[#26262B] text-zinc-300 hover:text-white cursor-pointer"
            >
              <RefreshCw className={`w-4 h-4 ${refreshingAll ? 'animate-spin text-[var(--vanta-accent)]' : ''}`} />
            </button>
            <button
              type="button"
              onClick={() => {
                setInspectErr(null);
                setShowAdd(true);
              }}
              className="inline-flex items-center gap-1 px-3 py-1.5 rounded-xl bg-[var(--vanta-accent)] text-white text-xs font-semibold hover:brightness-110 transition cursor-pointer"
            >
              <Plus className="w-3.5 h-3.5" />
              Add URL
            </button>
          </div>
        </div>

        <div className="flex gap-1.5 overflow-x-auto no-scrollbar pb-0.5">
          {TABS.map((t) => (
            <button
              key={t}
              type="button"
              onClick={() => setTab(t)}
              className={`px-3 py-1.5 rounded-lg text-xs font-medium border shrink-0 transition cursor-pointer ${
                tab === t
                  ? 'bg-[var(--vanta-accent)] border-[var(--vanta-accent)] text-white'
                  : 'bg-[#131316] border-[#26262B] text-zinc-400 hover:text-white'
              }`}
            >
              {t}
            </button>
          ))}
        </div>
      </header>

      <main className="max-w-4xl mx-auto px-4 md:px-6 pt-5 space-y-4">
        {tab === ExtensionTab.DISCOVER ? (
          <div className="space-y-3">
            {DISCOVER_EXTENSIONS.map((item) => {
              const isWebOnly = item.supportedResources.includes('configure');
              const installed = extensions.some((e) => e.id === item.id || e.sourceUrl === item.url);
              return (
                <div
                  key={item.id}
                  className="p-4 rounded-2xl bg-[#131316] border border-[#26262B] flex flex-col sm:flex-row sm:items-center justify-between gap-4"
                >
                  <div className="min-w-0">
                    <div className="flex flex-wrap items-center gap-1.5 mb-1">
                      <h3 className="text-sm font-semibold text-white">{item.name}</h3>
                      <MediaBadge text={item.detectedKind} tone="muted" />
                      {installed && <MediaBadge text="Installed" tone="success" />}
                    </div>
                    <p className="text-xs text-zinc-400 leading-relaxed">{item.description}</p>
                    <p className="text-[11px] font-mono text-zinc-600 truncate mt-1.5">{item.url}</p>
                  </div>
                  <div className="shrink-0">
                    {isWebOnly ? (
                      <a
                        href={item.url}
                        target="_blank"
                        rel="noopener noreferrer"
                        className="inline-flex items-center gap-1.5 px-3.5 py-2 rounded-xl bg-[#1A1A1F] border border-[#26262B] text-white text-xs font-medium hover:border-white/25 transition"
                      >
                        <ExternalLink className="w-3.5 h-3.5" />
                        Open Config
                      </a>
                    ) : (
                      <button
                        type="button"
                        disabled={installed || inspecting}
                        onClick={() => handleInspect(item.url)}
                        className="px-4 py-2 rounded-xl bg-[var(--vanta-accent)] text-white text-xs font-semibold hover:brightness-110 transition cursor-pointer disabled:opacity-45"
                      >
                        {installed ? 'Installed' : 'Install'}
                      </button>
                    )}
                  </div>
                </div>
              );
            })}
          </div>
        ) : (
          <>
            {tab === ExtensionTab.CLOUDSTREAM && (
              <div className="p-4 rounded-xl bg-[#1A1214] border border-amber-500/30 flex items-start gap-3 text-xs text-amber-200">
                <ShieldAlert className="w-4 h-4 shrink-0 mt-0.5 text-amber-400" />
                <p>
                  CloudStream <code className="font-mono">.cs3</code> plugins contain Android DEX bytecode and are
                  strictly unsupported for security. Only repository manifests can be inspected.
                </p>
              </div>
            )}

            {filteredExtensions.length === 0 ? (
              <VantaEmptyState
                title={`No items in ${tab}`}
                description="Add a Stremio manifest URL, Nuvio repository URL, or browse the Discover directory."
                actionLabel="Add URL"
                onAction={() => setShowAdd(true)}
              />
            ) : (
              <div className="space-y-3">
                {filteredExtensions.map((ext, idx) => (
                  <div
                    key={ext.id}
                    className="p-4 rounded-2xl bg-[#131316] border border-[#26262B] space-y-3"
                  >
                    <div className="flex items-start justify-between gap-3">
                      <div className="min-w-0 flex-1">
                        <div className="flex flex-wrap items-center gap-1.5 mb-1">
                          <h3 className="text-sm font-semibold text-white">{ext.name}</h3>
                          <MediaBadge text={`v${ext.version}`} tone="muted" />
                          <MediaBadge text={ext.kind} tone="muted" />
                          <MediaBadge text={ext.status} tone={statusTone(ext.status)} />
                          {ext.responseTimeMs != null && (
                            <span className="text-[10px] font-mono text-zinc-500">
                              {ext.responseTimeMs}ms
                            </span>
                          )}
                        </div>
                        <p className="text-xs text-zinc-400 leading-relaxed">{ext.description}</p>
                        <div className="flex flex-wrap gap-1.5 mt-2">
                          {ext.supportedResources.map((r) => (
                            <span
                              key={r}
                              className="px-1.5 py-0.5 rounded bg-white/5 text-[10px] text-zinc-400 uppercase"
                            >
                              {r}
                            </span>
                          ))}
                          {ext.lastCheckedEpochMs && (
                            <span className="text-[10px] text-zinc-600 ml-1">
                              Checked {TimeFormatters.formatRelativeTime(ext.lastCheckedEpochMs)}
                            </span>
                          )}
                        </div>
                        {ext.lastError && (
                          <p className="text-[11px] text-rose-400 mt-1.5">{ext.lastError}</p>
                        )}
                      </div>
                      <NoirSwitch checked={ext.enabled} onChange={() => toggleExtension(ext.id)} label={`Toggle ${ext.name}`} />
                    </div>

                    <div className="flex items-center justify-between pt-2 border-t border-[#1f1f24]">
                      <div className="flex items-center gap-1">
                        <button
                          type="button"
                          disabled={idx === 0}
                          onClick={() => moveExtensionPriority(ext.id, 'up')}
                          aria-label="Move priority up"
                          className="p-1.5 rounded-lg text-zinc-400 hover:text-white hover:bg-white/10 disabled:opacity-30 cursor-pointer"
                        >
                          <ArrowUp className="w-3.5 h-3.5" />
                        </button>
                        <button
                          type="button"
                          disabled={idx === filteredExtensions.length - 1}
                          onClick={() => moveExtensionPriority(ext.id, 'down')}
                          aria-label="Move priority down"
                          className="p-1.5 rounded-lg text-zinc-400 hover:text-white hover:bg-white/10 disabled:opacity-30 cursor-pointer"
                        >
                          <ArrowDown className="w-3.5 h-3.5" />
                        </button>
                        <span className="text-[10px] font-mono text-zinc-500 ml-1">
                          Priority {ext.priority}
                        </span>
                      </div>
                      <div className="flex items-center gap-1">
                        <button
                          type="button"
                          onClick={() => refreshExtension(ext.id)}
                          className="inline-flex items-center gap-1 px-2.5 py-1 rounded-lg text-xs text-zinc-300 hover:bg-white/10 cursor-pointer"
                        >
                          <RefreshCw className="w-3 h-3" /> Check
                        </button>
                        <button
                          type="button"
                          onClick={() => removeExtension(ext.id)}
                          className="inline-flex items-center gap-1 px-2.5 py-1 rounded-lg text-xs text-rose-400 hover:bg-rose-500/10 cursor-pointer"
                        >
                          <Trash2 className="w-3 h-3" /> Remove
                        </button>
                      </div>
                    </div>
                  </div>
                ))}
              </div>
            )}
          </>
        )}
      </main>

      {/* Add URL Modal */}
      {showAdd && (
        <NoirModal
          title="Add Extension URL"
          subtitle="Supports Stremio manifest.json, stremio://, Nuvio repos, and subtitle add-ons."
          onClose={() => setShowAdd(false)}
        >
          <form
            onSubmit={(e) => {
              e.preventDefault();
              handleInspect(urlInput);
            }}
            className="space-y-4"
          >
            <input
              type="text"
              required
              value={urlInput}
              onChange={(e) => setUrlInput(e.target.value)}
              placeholder="https://example.com/manifest.json"
              className="w-full h-10 px-3.5 rounded-xl bg-[#131316] border border-[#26262B] text-sm text-white focus:border-[var(--vanta-accent)] focus:outline-none"
            />
            {inspectErr && <p className="text-xs text-rose-400">{inspectErr}</p>}
            <button
              type="submit"
              disabled={inspecting}
              className="w-full h-10 rounded-xl bg-[var(--vanta-accent)] text-white text-sm font-semibold inline-flex items-center justify-center gap-2 cursor-pointer disabled:opacity-50"
            >
              {inspecting && <Loader2 className="w-4 h-4 animate-spin" />}
              Inspect Manifest
            </button>
          </form>
        </NoirModal>
      )}

      {/* Install Preview Approval Modal */}
      {preview && (
        <NoirModal title="Confirm Extension Install" onClose={() => setPreview(null)}>
          <div className="space-y-4">
            <div>
              <div className="flex flex-wrap items-center gap-1.5 mb-1">
                <h4 className="font-display text-base font-semibold text-white">{preview.name}</h4>
                <MediaBadge text={`v${preview.version}`} tone="muted" />
                <MediaBadge text={preview.detectedKind} accent />
              </div>
              <p className="text-xs text-zinc-400">{preview.description}</p>
            </div>

            {preview.isDuplicate && (
              <div className="p-3 rounded-xl bg-amber-500/10 border border-amber-500/30 text-xs text-amber-300 flex items-center gap-2">
                <AlertTriangle className="w-4 h-4 shrink-0" />
                Already installed. Installing again will overwrite it.
              </div>
            )}

            {preview.warning && (
              <div className="p-3 rounded-xl bg-amber-500/10 border border-amber-500/30 text-xs text-amber-200">
                {preview.warning}
              </div>
            )}

            <div>
              <p className="text-[11px] font-semibold uppercase tracking-wider text-zinc-500 mb-1.5">
                Permissions & Capabilities
              </p>
              <ul className="space-y-1 text-xs text-zinc-300">
                {preview.requiredPermissions.map((perm) => (
                  <li key={perm} className="flex items-center gap-2">
                    <CheckCircle2 className="w-3.5 h-3.5 text-emerald-400 shrink-0" />
                    {perm}
                  </li>
                ))}
              </ul>
            </div>

            <div className="flex gap-2">
              <button
                type="button"
                onClick={() => setPreview(null)}
                className="flex-1 h-10 rounded-xl bg-[#1A1A1F] border border-[#26262B] text-white text-sm font-medium cursor-pointer"
              >
                Cancel
              </button>
              <button
                type="button"
                onClick={() => {
                  installExtension(preview);
                  setPreview(null);
                  setUrlInput('');
                }}
                className="flex-1 h-10 rounded-xl bg-[var(--vanta-accent)] text-white text-sm font-semibold cursor-pointer"
              >
                Install
              </button>
            </div>
          </div>
        </NoirModal>
      )}

      {/* Import / Export Config Modal */}
      {showImport && (
        <NoirModal title="Import / Export Extension Config" onClose={() => setShowImport(false)}>
          <div className="space-y-3">
            <textarea
              value={importJson}
              onChange={(e) => setImportJson(e.target.value)}
              placeholder='Paste JSON: { "stremioUrls": ["https://..."] }'
              className="w-full h-40 p-3 rounded-xl bg-[#131316] border border-[#26262B] font-mono text-xs text-white focus:outline-none"
            />
            <div className="flex gap-2">
              <button
                type="button"
                onClick={async () => {
                  await navigator.clipboard?.writeText(exportExtensionConfigJson());
                  showToast('Current extension config copied', 'success');
                }}
                className="flex-1 h-10 rounded-xl bg-[#1A1A1F] border border-[#26262B] text-white text-xs font-medium cursor-pointer"
              >
                Copy Current
              </button>
              <button
                type="button"
                onClick={handleImportJson}
                className="flex-1 h-10 rounded-xl bg-[var(--vanta-accent)] text-white text-xs font-semibold cursor-pointer"
              >
                Import URLs
              </button>
            </div>
          </div>
        </NoirModal>
      )}

      {/* Error Logs Modal */}
      {showLogs && (
        <NoirModal title="Extension Error Logs" onClose={() => setShowLogs(false)}>
          {errorLogs.length === 0 ? (
            <p className="text-xs text-zinc-400 text-center py-6">No extension errors recorded.</p>
          ) : (
            <div className="space-y-2.5">
              <div className="flex justify-end">
                <button
                  type="button"
                  onClick={clearErrorLogs}
                  className="text-xs text-rose-400 hover:underline cursor-pointer"
                >
                  Clear All
                </button>
              </div>
              {errorLogs.map((log) => (
                <div key={log.id} className="p-3 rounded-xl bg-[#131316] border border-[#26262B] text-xs">
                  <div className="flex justify-between gap-2">
                    <span className="font-semibold text-white">{log.extensionName}</span>
                    <span className="text-[10px] text-zinc-500">
                      {TimeFormatters.formatRelativeTime(log.timestampEpochMs)}
                    </span>
                  </div>
                  <p className="text-rose-400 mt-1">{log.message}</p>
                </div>
              ))}
            </div>
          )}
        </NoirModal>
      )}
    </div>
  );
};
