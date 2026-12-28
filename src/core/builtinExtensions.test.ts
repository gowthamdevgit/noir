import test from 'node:test';
import assert from 'node:assert/strict';
import {
  BUILTIN_EXTENSION_CONFIG,
  BUILTIN_EXTENSIONS,
  BUILTIN_M3U_PLAYLISTS,
  mergeWithBuiltinExtensions,
} from './builtinExtensions';
import { UrlValidator } from './urlValidator';
import { ExtensionKind, ExtensionStatus } from '../models/types';

test('all user-provided URLs are present in BUILTIN_EXTENSIONS', () => {
  const builtinUrls = new Set(BUILTIN_EXTENSIONS.map((e) => e.sourceUrl.trim()));

  for (const url of BUILTIN_EXTENSION_CONFIG.stremioUrls) {
    assert.ok(builtinUrls.has(url), `Missing built-in Stremio URL: ${url}`);
  }
  for (const url of BUILTIN_EXTENSION_CONFIG.nuvioRepoUrls) {
    assert.ok(builtinUrls.has(url), `Missing built-in Nuvio repo URL: ${url}`);
  }
  for (const url of BUILTIN_EXTENSION_CONFIG.m3uUrls) {
    assert.ok(builtinUrls.has(url), `Missing built-in M3U URL: ${url}`);
  }
  assert.equal(BUILTIN_M3U_PLAYLISTS.length, 2);
});

test('mergeWithBuiltinExtensions preserves custom items and toggles while adding missing built-ins', () => {
  const existing = [
    {
      id: 'com.linvo.cinemeta',
      name: 'Cinemeta',
      version: '3.0.13',
      kind: ExtensionKind.STREMIO_ADDON,
      description: 'Old cinemeta',
      sourceUrl: 'https://v3-cinemeta.strem.io/manifest.json',
      enabled: false,
      priority: 100,
      providerCount: 1,
      supportedTypes: ['movie', 'series'],
      supportedResources: ['catalog', 'meta'],
      configurable: false,
      configurationRequired: false,
      status: ExtensionStatus.DISABLED,
    },
    {
      id: 'custom.user.addon',
      name: 'Custom Addon',
      version: '1.0.0',
      kind: ExtensionKind.STREMIO_ADDON,
      description: 'User custom',
      sourceUrl: 'https://custom.example.com/manifest.json',
      enabled: true,
      priority: 999,
      providerCount: 1,
      supportedTypes: ['movie'],
      supportedResources: ['stream'],
      configurable: false,
      configurationRequired: false,
      status: ExtensionStatus.HEALTHY,
    },
  ];

  const merged = mergeWithBuiltinExtensions(existing);
  assert.ok(merged.length >= BUILTIN_EXTENSIONS.length + 1);

  const cinemeta = merged.find((e) => e.id === 'com.linvo.cinemeta');
  assert.equal(cinemeta?.enabled, false, 'Should preserve user disabled toggle');
  assert.ok((cinemeta?.catalogs?.length ?? 0) >= 4, 'Should upgrade missing built-in catalogs');

  const custom = merged.find((e) => e.id === 'custom.user.addon');
  assert.ok(custom, 'Should preserve custom user addon');

  const tamilCatalog = merged.find((e) => e.id === 'org.nuvio.regionalcatalog');
  assert.ok(tamilCatalog, 'Should add missing built-in Tamil catalog addon');
});

test('UrlValidator.baseUrlWithoutManifest strips query strings on manifest URLs', () => {
  assert.equal(
    UrlValidator.baseUrlWithoutManifest(
      'https://bingecat.com/stremio/d85d210d-1e71-47a0-829b-dc3cd49a6b96/nuvio/manifest.json?bcv=81'
    ),
    'https://bingecat.com/stremio/d85d210d-1e71-47a0-829b-dc3cd49a6b96/nuvio'
  );
  assert.equal(
    UrlValidator.baseUrlWithoutManifest('https://seetiyo.aatralabs.workers.dev/manifest.json'),
    'https://seetiyo.aatralabs.workers.dev'
  );
});
