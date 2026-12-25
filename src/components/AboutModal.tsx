import React, { useEffect, useRef, useState } from 'react';
import {
  X,
  ArrowLeft,
  ChevronRight,
  Video,
  MapPin,
  Scissors,
  SunMoon,
  HardDrive,
  User,
  FileText,
  Scale,
  ShieldCheck,
  Code2
} from 'lucide-react';
import { strings, formatText } from '../i18n';

interface AboutModalProps {
  isOpen: boolean;
  onClose: () => void;
}

interface LicenceEntry {
  name: string;
  licence: string;
  note: string;
}

type AboutView = 'main' | 'licences' | 'privacy';

export const AboutModal: React.FC<AboutModalProps> = ({ isOpen, onClose }) => {
  const [view, setView] = useState<AboutView>('main');
  const [comingSoonNotice, setComingSoonNotice] = useState<string | null>(null);
  const comingSoonTimerRef = useRef<ReturnType<typeof setTimeout> | null>(null);

  const clearComingSoonTimer = () => {
    if (comingSoonTimerRef.current) {
      clearTimeout(comingSoonTimerRef.current);
      comingSoonTimerRef.current = null;
    }
  };

  const showComingSoon = () => {
    clearComingSoonTimer();
    setComingSoonNotice(strings.about.comingSoon);
    comingSoonTimerRef.current = setTimeout(() => {
      setComingSoonNotice(null);
      comingSoonTimerRef.current = null;
    }, 3000);
  };

  useEffect(() => {
    if (!isOpen) {
      clearComingSoonTimer();
      setView('main');
      setComingSoonNotice(null);
      return;
    }

    const handleKeyDown = (event: KeyboardEvent) => {
      if (event.key === 'Escape') {
        if (view !== 'main') {
          setView('main');
        } else {
          onClose();
        }
      }
    };
    window.addEventListener('keydown', handleKeyDown);
    return () => {
      window.removeEventListener('keydown', handleKeyDown);
      clearComingSoonTimer();
    };
  }, [isOpen, view, onClose]);

  if (!isOpen) return null;

  const webOpenSourceLicences: LicenceEntry[] = [
    { name: 'React & React DOM', licence: strings.about.licenceNames.mit, note: 'react, react-dom' },
    { name: 'Lucide React', licence: strings.about.licenceNames.isc, note: 'lucide-react' },
    { name: 'JSZip', licence: strings.about.licenceNames.jszip, note: 'jszip' },
    { name: 'Tailwind CSS', licence: strings.about.licenceNames.mit, note: 'tailwindcss, @tailwindcss/vite' },
    { name: 'Vite', licence: strings.about.licenceNames.mit, note: 'vite, @vitejs/plugin-react' },
    { name: 'TypeScript', licence: strings.about.licenceNames.apache2, note: 'typescript' }
  ];

  const appVersion = typeof __APP_VERSION__ === 'string' ? __APP_VERSION__ : '';
  const buildNumber =
    typeof import.meta !== 'undefined' &&
    import.meta.env &&
    typeof import.meta.env.VITE_APP_BUILD === 'string' &&
    import.meta.env.VITE_APP_BUILD.trim().length > 0
      ? import.meta.env.VITE_APP_BUILD.trim()
      : null;

  const versionLabel = buildNumber
    ? formatText(strings.about.versionWithBuild, { version: appVersion, build: buildNumber })
    : formatText(strings.about.versionOnly, { version: appVersion });

  const features = [
    { icon: Video, label: strings.about.features.recording },
    { icon: MapPin, label: strings.about.features.gps },
    { icon: Scissors, label: strings.about.features.segmentation },
    { icon: SunMoon, label: strings.about.features.dayNight },
    { icon: HardDrive, label: strings.about.features.storage }
  ];

  const handleBack = () => {
    if (view !== 'main') {
      setView('main');
    } else {
      onClose();
    }
  };

  return (
    <div
      className="fixed inset-0 z-50 bg-black/85 backdrop-blur-md flex items-center justify-center p-3 sm:p-6 select-none animate-fadeIn"
      onClick={onClose}
      role="dialog"
      aria-modal="true"
      aria-labelledby="about-modal-title"
    >
      <div
        className={`bg-neutral-900 border border-neutral-700/80 rounded-2xl w-full max-w-2xl max-h-[90vh] flex flex-col shadow-2xl overflow-hidden ${
          view === 'privacy' ? 'h-[85vh]' : ''
        }`}
        onClick={(e) => e.stopPropagation()}
      >
        {/* Header */}
        <div className="p-4 border-b border-neutral-800 flex items-center justify-between bg-neutral-950/70">
          <div className="flex items-center gap-3 min-w-0">
            <button
              type="button"
              onClick={handleBack}
              aria-label={strings.about.backAria}
              className="p-1.5 rounded-lg bg-neutral-800 hover:bg-neutral-700 text-neutral-300 transition shrink-0"
            >
              <ArrowLeft className="w-5 h-5" />
            </button>
            <div className="min-w-0">
              <h2
                id="about-modal-title"
                className="text-base font-bold text-white tracking-wide truncate"
              >
                {view === 'licences'
                  ? strings.about.licencesTitle
                  : view === 'privacy'
                    ? strings.about.privacyPolicyTitle
                    : strings.about.title}
              </h2>
              {view === 'licences' && (
                <p className="text-xs text-neutral-400 truncate">
                  {strings.about.licencesSubtitle}
                </p>
              )}
              {view === 'privacy' && (
                <p className="text-xs text-neutral-400 truncate">
                  {strings.about.privacyPolicySubtitle}
                </p>
              )}
            </div>
          </div>

          <button
            type="button"
            onClick={onClose}
            aria-label={strings.common.close}
            className="p-1.5 rounded-lg bg-neutral-800 hover:bg-neutral-700 text-neutral-300 transition shrink-0"
          >
            <X className="w-5 h-5" />
          </button>
        </div>

        {/* Body */}
        {view === 'main' ? (
          <div className="flex-1 overflow-y-auto p-5 space-y-6">
            {/* A. App Identity */}
            <div className="flex flex-col items-center text-center pt-2 pb-1">
              <div className="w-20 h-20 rounded-2xl overflow-hidden border border-cyan-500/50 shadow-lg bg-black mb-4">
                <img
                  src="/assets/aistudio/Neon_Road_Camera_Aperture_52fc4fc0.png"
                  alt={strings.common.appIconAlt}
                  className="w-full h-full object-cover"
                />
              </div>
              <h3 className="text-2xl font-bold text-white tracking-tight">
                {strings.common.appNameTitle}
              </h3>
              <p className="text-sm font-medium text-cyan-400 mt-1">
                {strings.about.tagline}
              </p>
              {/* B. Application Version */}
              <p className="text-xs font-mono text-neutral-400 mt-2 px-2.5 py-1 rounded-md bg-neutral-950/70 border border-neutral-800">
                {versionLabel}
              </p>
              <p className="text-xs sm:text-sm text-neutral-300 leading-relaxed max-w-lg mt-4">
                {strings.about.description}
              </p>
            </div>

            {/* C. Key Features (Implemented only) */}
            <div>
              <div className="flex items-center gap-2 mb-2.5">
                <Video className="w-4 h-4 text-cyan-400" />
                <h4 className="text-xs font-bold uppercase tracking-wider text-cyan-400">
                  {strings.about.featuresHeading}
                </h4>
              </div>
              <div className="bg-neutral-950/60 border border-neutral-800 rounded-xl divide-y divide-neutral-800/80">
                {features.map(({ icon: Icon, label }) => (
                  <div key={label} className="px-3.5 py-3 flex items-center gap-3">
                    <div className="w-8 h-8 rounded-lg bg-cyan-950/50 border border-cyan-500/20 flex items-center justify-center shrink-0">
                      <Icon className="w-4 h-4 text-cyan-400" />
                    </div>
                    <span className="text-sm text-neutral-200">{label}</span>
                  </div>
                ))}
              </div>
            </div>

            {/* D. Developer Information */}
            <div>
              <div className="flex items-center gap-2 mb-2.5">
                <User className="w-4 h-4 text-cyan-400" />
                <h4 className="text-xs font-bold uppercase tracking-wider text-cyan-400">
                  {strings.about.developerHeading}
                </h4>
              </div>
              <div className="bg-neutral-950/60 border border-neutral-800 rounded-xl px-3.5 py-3">
                <p className="text-sm font-medium text-white">
                  {formatText(strings.about.developerLabel, {
                    name: strings.about.developerName
                  })}
                </p>
              </div>
            </div>

            {/* E. Legal & Information Links */}
            <div>
              <div className="flex items-center gap-2 mb-2.5">
                <Scale className="w-4 h-4 text-cyan-400" />
                <h4 className="text-xs font-bold uppercase tracking-wider text-cyan-400">
                  {strings.about.legalHeading}
                </h4>
              </div>
              <div className="bg-neutral-950/60 border border-neutral-800 rounded-xl divide-y divide-neutral-800/80 overflow-hidden">
                <button
                  type="button"
                  onClick={() => {
                    clearComingSoonTimer();
                    setComingSoonNotice(null);
                    setView('privacy');
                  }}
                  className="w-full px-3.5 py-3 flex items-center justify-between text-left hover:bg-neutral-800/40 transition"
                >
                  <div className="flex items-center gap-3">
                    <ShieldCheck className="w-4 h-4 text-neutral-400" />
                    <span className="text-sm text-white">{strings.about.privacyPolicy}</span>
                  </div>
                  <ChevronRight className="w-4 h-4 text-neutral-500" />
                </button>

                <button
                  type="button"
                  onClick={showComingSoon}
                  className="w-full px-3.5 py-3 flex items-center justify-between text-left hover:bg-neutral-800/40 transition"
                >
                  <div className="flex items-center gap-3">
                    <FileText className="w-4 h-4 text-neutral-400" />
                    <span className="text-sm text-white">{strings.about.termsOfUse}</span>
                  </div>
                  <ChevronRight className="w-4 h-4 text-neutral-500" />
                </button>

                <button
                  type="button"
                  onClick={() => {
                    clearComingSoonTimer();
                    setComingSoonNotice(null);
                    setView('licences');
                  }}
                  className="w-full px-3.5 py-3 flex items-center justify-between text-left hover:bg-neutral-800/40 transition"
                >
                  <div className="flex items-center gap-3">
                    <Code2 className="w-4 h-4 text-neutral-400" />
                    <span className="text-sm text-white">{strings.about.openSourceLicences}</span>
                  </div>
                  <ChevronRight className="w-4 h-4 text-neutral-500" />
                </button>
              </div>

              {comingSoonNotice && (
                <div
                  role="status"
                  className="mt-2.5 px-3.5 py-2.5 rounded-xl bg-neutral-950/80 border border-neutral-700 text-xs text-neutral-300 flex items-center justify-between gap-3"
                >
                  <span>{comingSoonNotice}</span>
                  <button
                    type="button"
                    onClick={() => {
                      clearComingSoonTimer();
                      setComingSoonNotice(null);
                    }}
                    className="text-neutral-400 hover:text-white transition shrink-0"
                    aria-label={strings.common.close}
                  >
                    <X className="w-3.5 h-3.5" />
                  </button>
                </div>
              )}
            </div>

            {/* F. Copyright Notice */}
            <p className="text-center text-[11px] text-neutral-500 pt-2 pb-1">
              {strings.about.copyright}
            </p>
          </div>
        ) : view === 'privacy' ? (
          <div className="flex-1 min-h-0 flex flex-col bg-[#0c0c0f]">
            <iframe
              src={strings.about.privacyPolicyUrl}
              title={strings.about.privacyPolicy}
              sandbox=""
              referrerPolicy="no-referrer"
              className="w-full flex-1 border-0 bg-[#0c0c0f]"
            />
          </div>
        ) : (
          <div className="flex-1 overflow-y-auto p-5 space-y-2.5">
            {webOpenSourceLicences.map((item) => (
              <div
                key={item.name}
                className="bg-neutral-950/60 border border-neutral-800 rounded-xl px-4 py-3 flex items-center justify-between gap-4"
              >
                <div className="min-w-0">
                  <div className="text-sm font-semibold text-white truncate">{item.name}</div>
                  <div className="text-[11px] font-mono text-neutral-500 truncate mt-0.5">
                    {item.note}
                  </div>
                </div>
                <span className="text-xs text-cyan-400 font-medium shrink-0">
                  {item.licence}
                </span>
              </div>
            ))}
          </div>
        )}
      </div>
    </div>
  );
};
