import React, { useState } from 'react';
import {
  Navigation,
  MapPin,
  SlidersHorizontal,
  EyeOff,
  ExternalLink,
  CornerUpLeft,
  CornerUpRight,
  Compass,
  Map as MapIcon
} from 'lucide-react';
import { DriveSideOption, TrafficSideOption, SpeedUnitOption } from '../types/dashcam';

export interface SplitScreenNavPaneProps {
  selectedNavApp: string;
  destination: string;
  onDestinationChange: (val: string) => void;
  latitude: number;
  longitude: number;
  speedKmh: number;
  speedMph: number;
  speedUnit: SpeedUnitOption;
  driveSide: DriveSideOption;
  trafficSide: TrafficSideOption;
  nightModeEnabled: boolean;
  onHideNav: () => void;
  onOpenNavSettings: () => void;
}

const NAV_APP_META: Record<
  string,
  { name: string; packageName: string; webUrl: (q: string) => string }
> = {
  google_maps: {
    name: 'Google Maps',
    packageName: 'com.google.android.apps.maps',
    webUrl: (q: string) =>
      `https://www.google.com/maps/dir/?api=1&destination=${encodeURIComponent(q || 'Current Location')}`
  },
  waze: {
    name: 'Waze Navigation',
    packageName: 'com.waze',
    webUrl: (q: string) =>
      `https://www.waze.com/ul?q=${encodeURIComponent(q || 'Traffic')}`
  },
  osm: {
    name: 'OsmAnd Maps',
    packageName: 'net.osmand',
    webUrl: () => 'https://www.openstreetmap.org'
  }
};

export const SplitScreenNavPane: React.FC<SplitScreenNavPaneProps> = ({
  selectedNavApp,
  destination,
  onDestinationChange,
  latitude,
  longitude,
  speedKmh,
  speedMph,
  speedUnit,
  driveSide,
  trafficSide,
  nightModeEnabled,
  onHideNav,
  onOpenNavSettings
}) => {
  const [viewMode, setViewMode] = useState<'ROUTE' | 'MAP'>('ROUTE');

  const isRhd = driveSide === 'RHD';
  const isLeftTraffic = trafficSide === 'LEFT';
  const isMph = speedUnit === 'MPH';
  const appMeta = NAV_APP_META[selectedNavApp] || NAV_APP_META.google_maps;
  const externalUrl = appMeta.webUrl(destination);

  const displaySpeed = Math.round(isMph ? speedMph : speedKmh);
  const unitLabel = isMph ? 'm/hr' : 'km/hr';

  const accentText = nightModeEnabled ? 'text-amber-400' : 'text-cyan-400';
  const accentStroke = nightModeEnabled ? '#f59e0b' : '#22d3ee';
  const laneStroke = nightModeEnabled ? '#fbbf24' : '#facc15';

  // OpenStreetMap live viewport bounding box centered on vehicle coordinates
  const delta = 0.012;
  const osmEmbedUrl = `https://www.openstreetmap.org/export/embed.html?bbox=${(
    longitude - delta
  ).toFixed(5)},${(latitude - delta).toFixed(5)},${(longitude + delta).toFixed(5)},${(
    latitude + delta
  ).toFixed(5)}&layer=mapnik&marker=${latitude.toFixed(5)},${longitude.toFixed(5)}`;

  return (
    <div
      className={`w-full h-full flex flex-col select-none transition-colors duration-300 ${
        nightModeEnabled
          ? 'bg-neutral-950 text-amber-100'
          : 'bg-neutral-950 text-white'
      }`}
    >
      {/* Top Companion Nav Header */}
      <div
        className={`px-3 py-2.5 border-b flex items-center justify-between gap-2 ${
          isRhd ? 'flex-row-reverse' : 'flex-row'
        } ${
          nightModeEnabled
            ? 'bg-black border-amber-950/80'
            : 'bg-neutral-900/90 border-neutral-800'
        }`}
      >
        <div className={`flex items-center gap-2 min-w-0 ${isRhd ? 'flex-row-reverse' : 'flex-row'}`}>
          <div
            className={`w-7 h-7 rounded-lg flex items-center justify-center shrink-0 border ${
              nightModeEnabled
                ? 'bg-amber-950/80 border-amber-700/60 text-amber-300'
                : 'bg-cyan-950/80 border-cyan-500/50 text-cyan-300'
            }`}
          >
            <Navigation className="w-4 h-4" />
          </div>
          <div className={`min-w-0 ${isRhd ? 'text-right' : 'text-left'}`}>
            <div className="text-xs font-bold tracking-wide truncate">{appMeta.name}</div>
            <div className="text-[10px] font-mono text-neutral-400 truncate">
              SPLIT SCREEN · {driveSide} · {isLeftTraffic ? 'DRIVE L' : 'DRIVE R'}
            </div>
          </div>
        </div>

        <div className={`flex items-center gap-1.5 shrink-0 ${isRhd ? 'flex-row-reverse' : 'flex-row'}`}>
          {/* Route HUD vs Interactive Live Map Toggle */}
          <button
            type="button"
            onClick={() => setViewMode(prev => (prev === 'ROUTE' ? 'MAP' : 'ROUTE'))}
            className={`px-2 py-1 rounded-md text-[10px] font-mono font-bold border transition flex items-center gap-1 cursor-pointer ${
              nightModeEnabled
                ? 'bg-neutral-900 hover:bg-neutral-800 border-amber-900/60 text-amber-300'
                : 'bg-neutral-800 hover:bg-neutral-700 border-neutral-700 text-cyan-300'
            }`}
            title={viewMode === 'ROUTE' ? 'Switch to Live OSM Map View' : 'Switch to Turn-by-Turn Route View'}
          >
            {viewMode === 'ROUTE' ? <MapIcon className="w-3 h-3" /> : <Compass className="w-3 h-3" />}
            <span>{viewMode === 'ROUTE' ? 'MAP' : 'ROUTE'}</span>
          </button>

          {/* Configure / Select Navigation App */}
          <button
            type="button"
            onClick={onOpenNavSettings}
            className={`px-2 py-1 rounded-md text-[10px] font-mono font-bold border transition flex items-center gap-1 cursor-pointer ${
              nightModeEnabled
                ? 'bg-neutral-900 hover:bg-neutral-800 border-amber-900/60 text-amber-200'
                : 'bg-neutral-800 hover:bg-neutral-700 border-neutral-700 text-neutral-200'
            }`}
            title="Select companion navigation app & split settings"
          >
            <SlidersHorizontal className="w-3 h-3" />
            <span>APPS</span>
          </button>

          {/* Hide Nav to Background */}
          <button
            type="button"
            onClick={onHideNav}
            className={`px-2 py-1 rounded-md text-[10px] font-bold border transition flex items-center gap-1 cursor-pointer ${
              nightModeEnabled
                ? 'bg-amber-950/70 hover:bg-amber-900 border-amber-700/60 text-amber-200'
                : 'bg-neutral-800 hover:bg-neutral-700 border-neutral-700 text-neutral-200'
            }`}
            title="Hide navigation in the background (resumes instant state when NAV is tapped again)"
          >
            <EyeOff className="w-3 h-3" />
            <span className="hidden sm:inline">HIDE</span>
          </button>
        </div>
      </div>

      {/* Destination Input Bar (Persists when hidden in background) */}
      <div
        className={`px-3 py-2 border-b ${
          nightModeEnabled ? 'bg-black/80 border-amber-950/60' : 'bg-neutral-950 border-neutral-800/80'
        }`}
      >
        <div className="relative">
          <MapPin
            className={`w-3.5 h-3.5 ${accentText} absolute top-1/2 -translate-y-1/2 ${
              isRhd ? 'right-2.5' : 'left-2.5'
            }`}
          />
          <input
            type="text"
            value={destination}
            onChange={(e) => onDestinationChange(e.target.value)}
            placeholder={`Search destination in ${appMeta.name}...`}
            className={`w-full rounded-lg border py-1.5 text-xs placeholder-neutral-500 focus:outline-none transition ${
              nightModeEnabled
                ? 'bg-neutral-900 border-amber-900/60 text-amber-100 focus:border-amber-500'
                : 'bg-neutral-900 border-neutral-800 text-white focus:border-cyan-500'
            } ${isRhd ? 'pr-8 pl-2.5 text-right' : 'pl-8 pr-2.5 text-left'}`}
          />
        </div>
      </div>

      {/* Active Navigation Viewport */}
      <div className="flex-1 relative overflow-hidden flex flex-col">
        {viewMode === 'MAP' ? (
          <div className="flex-1 relative bg-neutral-900">
            <iframe
              title={`${appMeta.name} Split View`}
              src={osmEmbedUrl}
              className={`w-full h-full border-0 ${nightModeEnabled ? 'invert hue-rotate-180 brightness-90 contrast-110' : 'invert-[0.9] hue-rotate-180'}`}
              loading="lazy"
            />
            <div
              className={`absolute bottom-2.5 ${
                isRhd ? 'left-2.5' : 'right-2.5'
              } px-2.5 py-1 rounded-md text-[10px] font-mono bg-black/85 border border-neutral-700 text-neutral-200 backdrop-blur-sm`}
            >
              {latitude.toFixed(4)}°, {longitude.toFixed(4)}° · {displaySpeed} {unitLabel}
            </div>
          </div>
        ) : (
          <div className="flex-1 p-3 flex flex-col justify-between gap-2.5 bg-gradient-to-b from-neutral-950 via-neutral-950 to-black">
            {/* Next Turn Guidance Banner */}
            <div
              className={`rounded-xl p-3 border flex items-center justify-between gap-3 ${
                isRhd ? 'flex-row-reverse text-right' : 'flex-row text-left'
              } ${
                nightModeEnabled
                  ? 'bg-amber-950/30 border-amber-700/60'
                  : 'bg-emerald-950/35 border-emerald-600/50'
              }`}
            >
              <div className={`flex items-center gap-2.5 ${isRhd ? 'flex-row-reverse' : 'flex-row'}`}>
                <div
                  className={`w-10 h-10 rounded-lg flex items-center justify-center shrink-0 ${
                    nightModeEnabled ? 'bg-amber-500/20 text-amber-300' : 'bg-emerald-500/20 text-emerald-300'
                  }`}
                >
                  {isLeftTraffic ? (
                    <CornerUpLeft className="w-6 h-6" />
                  ) : (
                    <CornerUpRight className="w-6 h-6" />
                  )}
                </div>
                <div>
                  <div className="text-sm font-black tracking-tight text-white">
                    {destination.trim()
                      ? `En route to ${destination.trim()}`
                      : isLeftTraffic
                        ? 'Keep Left · 350 m'
                        : 'Keep Right · 350 m'}
                  </div>
                  <div className="text-[11px] font-mono text-neutral-300">
                    ETA 12 min · {isMph ? '8.4 mi' : '13.5 km'} remaining · {displaySpeed} {unitLabel}
                  </div>
                </div>
              </div>
            </div>

            {/* Live Vector Route Corridor Canvas (Mirrored dynamically to trafficSide) */}
            <div className="flex-1 min-h-[140px] rounded-xl border border-neutral-800/90 bg-neutral-900/50 overflow-hidden relative">
              <svg viewBox="0 0 280 180" className="w-full h-full" preserveAspectRatio="xMidYMid slice">
                <rect x="0" y="0" width="280" height="180" fill="#070a10" />
                {/* Subtle Grid */}
                <path
                  d="M0 45 H280 M0 90 H280 M0 135 H280 M70 0 V180 M140 0 V180 M210 0 V180"
                  stroke="rgba(148, 163, 184, 0.08)"
                  strokeWidth="1"
                />
                {/* Road Corridor Perspective */}
                <polygon
                  points="108,12 172,12 252,172 28,172"
                  fill="#171717"
                  stroke="#334155"
                  strokeWidth="1.5"
                />
                {/* Center Divider */}
                <line
                  x1="140"
                  y1="12"
                  x2="140"
                  y2="172"
                  stroke={laneStroke}
                  strokeWidth="3"
                  strokeDasharray="12 10"
                >
                  <animate
                    attributeName="stroke-dashoffset"
                    from="22"
                    to="0"
                    dur="0.6s"
                    repeatCount="indefinite"
                  />
                </line>
                {/* Travel Route Highlight */}
                <path
                  d={isLeftTraffic ? 'M 88 158 L 122 22' : 'M 192 158 L 158 22'}
                  stroke={accentStroke}
                  strokeWidth="6"
                  strokeLinecap="round"
                  strokeDasharray="12 8"
                  fill="none"
                >
                  <animate
                    attributeName="stroke-dashoffset"
                    from="20"
                    to="0"
                    dur="0.45s"
                    repeatCount="indefinite"
                  />
                </path>
                {/* Navigation Puck */}
                <polygon
                  points={isLeftTraffic ? '92,124 76,144 92,138 108,144' : '188,124 172,144 188,138 204,144'}
                  fill={accentStroke}
                />
                {/* Opposite Lane Indicator */}
                <text
                  x={isLeftTraffic ? '194' : '86'}
                  y="112"
                  textAnchor="middle"
                  fill="#64748b"
                  fontSize="10"
                  fontFamily="monospace"
                >
                  ONCOMING
                </text>
              </svg>

              <div
                className={`absolute top-2.5 ${
                  isRhd ? 'left-2.5' : 'right-2.5'
                } px-2 py-1 rounded bg-black/80 border border-neutral-800 text-[10px] font-mono text-neutral-300`}
              >
                GPS: {latitude.toFixed(4)}°, {longitude.toFixed(4)}°
              </div>
            </div>
          </div>
        )}
      </div>

      {/* Bottom Footer Actions */}
      <div
        className={`px-3 py-2 border-t flex items-center justify-between gap-2 text-[11px] ${
          isRhd ? 'flex-row-reverse' : 'flex-row'
        } ${
          nightModeEnabled ? 'bg-black border-amber-950/80' : 'bg-neutral-900/80 border-neutral-800'
        }`}
      >
        <span className="font-mono text-neutral-400 truncate">
          {appMeta.packageName}
        </span>

        <a
          href={externalUrl}
          target="_blank"
          rel="noopener noreferrer"
          className={`px-2.5 py-1 rounded-md font-bold flex items-center gap-1 shrink-0 transition ${
            nightModeEnabled
              ? 'bg-amber-600 hover:bg-amber-500 text-black'
              : 'bg-cyan-600 hover:bg-cyan-500 text-white'
          }`}
        >
          <span>Open Full App</span>
          <ExternalLink className="w-3 h-3" />
        </a>
      </div>
    </div>
  );
};
