import React, { useState } from 'react';
import {
  X,
  Download,
  Copy,
  Check,
  FileCode,
  Folder,
  Layers,
  ChevronRight,
  ChevronDown,
  Terminal,
  Cpu,
  Shield,
  FileText
} from 'lucide-react';
import JSZip from 'jszip';
import { ANDROID_PROJECT_FILES, AndroidProjectFile } from '../services/androidProjectFiles';
import { strings, formatText } from '../i18n';

interface AndroidProjectExplorerProps {
  isOpen: boolean;
  onClose: () => void;
}

export const AndroidProjectExplorer: React.FC<AndroidProjectExplorerProps> = ({
  isOpen,
  onClose
}) => {
  const [selectedFile, setSelectedFile] = useState<AndroidProjectFile>(ANDROID_PROJECT_FILES[0]);
  const [copied, setCopied] = useState(false);
  const [isZipping, setIsZipping] = useState(false);
  const [activeTab, setActiveTab] = useState<'files' | 'architecture' | 'device_checklist'>('files');
  const [fileFilter, setFileFilter] = useState('');

  if (!isOpen) return null;

  const handleCopyCode = () => {
    navigator.clipboard.writeText(selectedFile.content);
    setCopied(true);
    setTimeout(() => setCopied(false), 2000);
  };

  const renderIconVariant = async (
    img: HTMLImageElement,
    canvasSize: number,
    drawSize: number,
    circularMask: boolean
  ): Promise<Blob | null> => {
    const canvas = document.createElement('canvas');
    canvas.width = canvasSize;
    canvas.height = canvasSize;
    const ctx = canvas.getContext('2d');
    if (!ctx) return null;

    if (circularMask) {
      ctx.beginPath();
      ctx.arc(canvasSize / 2, canvasSize / 2, canvasSize / 2, 0, Math.PI * 2);
      ctx.closePath();
      ctx.clip();
    }

    const offset = (canvasSize - drawSize) / 2;
    ctx.drawImage(img, offset, offset, drawSize, drawSize);

    return new Promise((resolve) => canvas.toBlob((blob) => resolve(blob), 'image/png'));
  };

  const handleDownloadZip = async () => {
    setIsZipping(true);
    try {
      const zip = new JSZip();

      // Populate files into zip folder
      for (const file of ANDROID_PROJECT_FILES) {
        zip.file(file.path, file.content);
      }

      // Generate complete mipmap densities (ic_launcher + ic_launcher_round) and adaptive foreground
      try {
        const iconRes = await fetch('/assets/aistudio/Neon_Road_Camera_Aperture_52fc4fc0.png');
        if (iconRes.ok) {
          const iconBlob = await iconRes.blob();
          const iconUrl = URL.createObjectURL(iconBlob);
          try {
            const img = await new Promise<HTMLImageElement>((resolve, reject) => {
              const image = new Image();
              image.onload = () => resolve(image);
              image.onerror = reject;
              image.src = iconUrl;
            });

            const densities: Array<{ dir: string; size: number }> = [
              { dir: 'mipmap-mdpi', size: 48 },
              { dir: 'mipmap-hdpi', size: 72 },
              { dir: 'mipmap-xhdpi', size: 96 },
              { dir: 'mipmap-xxhdpi', size: 144 },
              { dir: 'mipmap-xxxhdpi', size: 192 }
            ];

            for (const { dir, size } of densities) {
              const squarePng = await renderIconVariant(img, size, size, false);
              const roundPng = await renderIconVariant(img, size, size, true);
              if (squarePng) zip.file(`app/src/main/res/${dir}/ic_launcher.png`, squarePng);
              if (roundPng) zip.file(`app/src/main/res/${dir}/ic_launcher_round.png`, roundPng);
            }

            const foregroundPng = await renderIconVariant(img, 432, 288, false);
            if (foregroundPng) {
              zip.file('app/src/main/res/drawable-nodpi/ic_launcher_foreground.png', foregroundPng);
            }
          } finally {
            URL.revokeObjectURL(iconUrl);
          }
        }
      } catch (iconErr) {
        console.warn('Could not bundle icon binaries into ZIP', iconErr);
      }

      // Add standard gradle wrapper properties
      zip.file('gradle/wrapper/gradle-wrapper.properties',
`distributionBase=GRADLE_USER_HOME
distributionPath=wrapper/dists
distributionUrl=https\\://services.gradle.org/distributions/gradle-8.10.2-bin.zip
networkTimeout=10000
validateDistributionUrl=true`);

      // Add proguard rules
      zip.file('app/proguard-rules.pro',
`# Add project specific ProGuard rules here.
-keep class com.rydecam.app.database.** { *; }
-keep class com.rydecam.app.incident.** { *; }`);

      const content = await zip.generateAsync({ type: 'blob' });
      const url = URL.createObjectURL(content);
      const a = document.createElement('a');
      a.href = url;
      a.download = 'RydeCam-Android-Project.zip';
      document.body.appendChild(a);
      a.click();
      document.body.removeChild(a);
      URL.revokeObjectURL(url);
    } catch (err) {
      console.error('Failed to create ZIP', err);
    } finally {
      setIsZipping(false);
    }
  };

  return (
    <div className="fixed inset-0 z-50 bg-black/90 backdrop-blur-md flex items-center justify-center p-3 sm:p-6 select-none animate-fadeIn">
      <div className="bg-neutral-900 border border-neutral-700/80 rounded-2xl w-full max-w-5xl h-[92vh] flex flex-col shadow-2xl overflow-hidden">

        {/* Modal Top Bar */}
        <div className="p-4 border-b border-neutral-800 flex items-center justify-between bg-neutral-950/80">
          <div className="flex items-center gap-3">
            <div className="w-8 h-8 rounded-lg overflow-hidden border border-cyan-500/60 shadow-md bg-black shrink-0">
              <img
                src="/assets/aistudio/Neon_Road_Camera_Aperture_52fc4fc0.png"
                alt={strings.common.appIconAlt}
                className="w-full h-full object-cover"
              />
            </div>
            <div>
              <h2 className="text-sm font-bold text-white flex items-center gap-2">
                <span>{strings.projectExplorer.title}</span>
                <span className="text-[10px] bg-red-950 text-red-300 border border-red-800 px-2 py-0.5 rounded font-mono font-bold">
                  {strings.common.packageName}
                </span>
                <span className="text-[10px] bg-emerald-950 text-emerald-300 border border-emerald-800 px-2 py-0.5 rounded font-mono">
                  {strings.projectExplorer.stackBadge}
                </span>
              </h2>
              <p className="text-[11px] text-neutral-400">
                {strings.projectExplorer.subtitlePrefix}{' '}
                <span className="text-cyan-400 font-mono">{strings.common.packageName}</span>{' '}
                {strings.projectExplorer.subtitleMiddle}{' '}
                <span className="text-white font-mono">{strings.common.appNameTitle}</span>{' '}
                {strings.projectExplorer.subtitleSuffix}
              </p>
            </div>
          </div>

          <div className="flex items-center gap-2">
            <button
              onClick={handleDownloadZip}
              disabled={isZipping}
              className="flex items-center gap-1.5 px-3 py-1.5 bg-gradient-to-r from-emerald-600 to-emerald-500 hover:from-emerald-500 hover:to-emerald-400 text-white rounded-lg text-xs font-bold shadow-lg shadow-emerald-900/40 transition active:scale-95"
            >
              <Download className="w-3.5 h-3.5" />
              <span>{isZipping ? strings.projectExplorer.bundlingBtn : strings.projectExplorer.downloadZipBtn}</span>
            </button>

            <button
              onClick={onClose}
              aria-label={strings.common.close}
              className="p-1.5 rounded-lg bg-neutral-800 hover:bg-neutral-700 text-neutral-300 transition"
            >
              <X className="w-5 h-5" />
            </button>
          </div>
        </div>

        {/* Navigation Tabs */}
        <div className="flex border-b border-neutral-800 bg-neutral-950/40 px-4 text-xs font-bold">
          <button
            onClick={() => setActiveTab('files')}
            className={`py-2.5 px-3 border-b-2 transition flex items-center gap-1.5 ${
              activeTab === 'files'
                ? 'border-cyan-400 text-cyan-300'
                : 'border-transparent text-neutral-400 hover:text-neutral-200'
            }`}
          >
            <FileCode className="w-3.5 h-3.5" />
            <span>{formatText(strings.projectExplorer.tabFiles, { count: ANDROID_PROJECT_FILES.length })}</span>
          </button>

          <button
            onClick={() => setActiveTab('architecture')}
            className={`py-2.5 px-3 border-b-2 transition flex items-center gap-1.5 ${
              activeTab === 'architecture'
                ? 'border-cyan-400 text-cyan-300'
                : 'border-transparent text-neutral-400 hover:text-neutral-200'
            }`}
          >
            <Cpu className="w-3.5 h-3.5" />
            <span>{strings.projectExplorer.tabArchitecture}</span>
          </button>

          <button
            onClick={() => setActiveTab('device_checklist')}
            className={`py-2.5 px-3 border-b-2 transition flex items-center gap-1.5 ${
              activeTab === 'device_checklist'
                ? 'border-cyan-400 text-cyan-300'
                : 'border-transparent text-neutral-400 hover:text-neutral-200'
            }`}
          >
            <Shield className="w-3.5 h-3.5" />
            <span>{strings.projectExplorer.tabChecklist}</span>
          </button>
        </div>

        {/* Tab 1: Source Code Explorer */}
        {activeTab === 'files' && (
          <div className="flex-1 flex flex-col md:flex-row overflow-hidden">
            {/* File List Sidebar */}
            <div className="w-full md:w-80 border-r border-neutral-800 bg-neutral-950/50 flex flex-col overflow-hidden">
              <div className="p-2 border-b border-neutral-800">
                <input
                  type="text"
                  placeholder={formatText(strings.projectExplorer.filterPlaceholder, { count: ANDROID_PROJECT_FILES.length })}
                  value={fileFilter}
                  onChange={(e) => setFileFilter(e.target.value)}
                  className="w-full bg-neutral-900 border border-neutral-800 rounded px-2.5 py-1 text-xs text-white placeholder-neutral-500 focus:outline-none focus:border-cyan-400 font-mono"
                />
              </div>
              <div className="flex-1 overflow-y-auto p-2 space-y-1">
                <div className="flex items-center justify-between px-2 py-1">
                  <span className="text-[10px] font-bold text-neutral-500 uppercase tracking-widest block">
                    {formatText(strings.projectExplorer.projectFilesHeading, {
                      count: ANDROID_PROJECT_FILES.filter(
                        f =>
                          f.path.toLowerCase().includes(fileFilter.toLowerCase()) ||
                          f.name.toLowerCase().includes(fileFilter.toLowerCase())
                      ).length
                    })}
                  </span>
                  <span className="text-[9px] font-mono text-cyan-400">{strings.common.packageName}</span>
                </div>
                {ANDROID_PROJECT_FILES
                  .filter(f => f.path.toLowerCase().includes(fileFilter.toLowerCase()) || f.name.toLowerCase().includes(fileFilter.toLowerCase()))
                  .map(file => {
                    const isSelected = selectedFile.path === file.path;
                    return (
                      <button
                        key={file.path}
                        onClick={() => setSelectedFile(file)}
                        className={`w-full text-left px-2.5 py-1.5 rounded-lg text-xs font-mono transition flex items-center justify-between ${
                          isSelected
                            ? 'bg-cyan-950/80 text-cyan-300 border border-cyan-700/80'
                            : 'text-neutral-400 hover:bg-neutral-900 hover:text-neutral-200'
                        }`}
                      >
                        <div className="flex items-center gap-2 truncate">
                          <FileCode className="w-3.5 h-3.5 shrink-0 text-neutral-500" />
                          <span className="truncate">{file.name}</span>
                        </div>
                      </button>
                    );
                  })}
              </div>
            </div>

            {/* Code Viewer */}
            <div className="flex-1 flex flex-col bg-neutral-950 overflow-hidden">
              <div className="p-2.5 px-4 bg-neutral-900/60 border-b border-neutral-800 flex items-center justify-between">
                <span className="text-xs font-mono text-cyan-400 font-semibold">
                  {selectedFile.path}
                </span>
                <button
                  onClick={handleCopyCode}
                  className="flex items-center gap-1 text-[11px] font-semibold text-neutral-300 hover:text-white bg-neutral-800 hover:bg-neutral-700 px-2 py-1 rounded transition"
                >
                  {copied ? <Check className="w-3 h-3 text-emerald-400" /> : <Copy className="w-3 h-3" />}
                  <span>{copied ? strings.projectExplorer.copiedBtn : strings.projectExplorer.copyCodeBtn}</span>
                </button>
              </div>

              <div className="flex-1 overflow-auto p-4 font-mono text-xs text-neutral-300 leading-relaxed bg-neutral-950">
                <pre className="whitespace-pre">{selectedFile.content}</pre>
              </div>
            </div>
          </div>
        )}

        {/* Tab 2: Architecture & Permissions */}
        {activeTab === 'architecture' && (
          <div className="flex-1 overflow-y-auto p-6 space-y-6 text-neutral-300">
            <div>
              <h3 className="text-sm font-bold text-white mb-2 flex items-center gap-2">
                <Cpu className="w-4 h-4 text-cyan-400" />
                <span>{strings.projectExplorer.archHeading}</span>
              </h3>
              <p className="text-xs text-neutral-400 leading-relaxed mb-3">
                {strings.projectExplorer.archDesc}
              </p>

              <div className="grid grid-cols-1 md:grid-cols-2 gap-3 text-xs">
                {strings.projectExplorer.archCards.map((card, i) => (
                  <div key={i} className="p-3 bg-neutral-950 border border-neutral-800 rounded-xl">
                    <h4 className="font-bold text-cyan-300 mb-1">{card.title}</h4>
                    <p className="text-neutral-400 text-[11px]">
                      {card.desc}
                    </p>
                  </div>
                ))}
              </div>
            </div>

            <div className="pt-4 border-t border-neutral-800">
              <h3 className="text-sm font-bold text-white mb-2">{strings.projectExplorer.permissionsHeading}</h3>
              <div className="bg-neutral-950 border border-neutral-800 rounded-xl p-4 text-xs font-mono space-y-1.5 text-neutral-400">
                <p>
                  <span className="text-cyan-400">{strings.projectExplorer.permissionsMinSdkLabel}</span>{' '}
                  {strings.projectExplorer.permissionsMinSdkDesc}
                </p>
                <p>
                  <span className="text-cyan-400">{strings.projectExplorer.permissionsTargetSdkLabel}</span>{' '}
                  {strings.projectExplorer.permissionsTargetSdkDesc}
                </p>
                {strings.projectExplorer.permissionsList.map((perm, i) => (
                  <p key={i}>{perm}</p>
                ))}
              </div>
            </div>
          </div>
        )}

        {/* Tab 3: Physical Device Test Checklist */}
        {activeTab === 'device_checklist' && (
          <div className="flex-1 overflow-y-auto p-6 space-y-4 text-neutral-300">
            <div>
              <h3 className="text-sm font-bold text-white mb-1">{strings.projectExplorer.checklistHeading}</h3>
              <p className="text-xs text-neutral-400">
                {strings.projectExplorer.checklistDesc}
              </p>
            </div>

            <div className="space-y-2.5 text-xs">
              {strings.projectExplorer.checklistItems.map((item, i) => (
                <div key={i} className="p-3 bg-neutral-950 border border-neutral-800 rounded-xl flex items-start gap-3">
                  <div className="w-5 h-5 rounded-full bg-cyan-950 text-cyan-400 border border-cyan-800 flex items-center justify-center font-bold text-[10px] shrink-0 mt-0.5">
                    {i + 1}
                  </div>
                  <div>
                    <h4 className="font-bold text-white mb-0.5">{item.title}</h4>
                    <p className="text-neutral-400 text-[11px] leading-relaxed">{item.desc}</p>
                  </div>
                </div>
              ))}
            </div>
          </div>
        )}

      </div>
    </div>
  );
};
