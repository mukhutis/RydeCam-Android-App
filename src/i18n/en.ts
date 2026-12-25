/**
 * Centralized English (en) UI string catalog for the RydeCam web companion app.
 *
 * Variable placeholders use `{token}` syntax and are substituted via `formatText(template, params)`
 * from `src/i18n/index.ts`. Keep `{token}` names identical across all future locale files.
 * Example: formatText(strings.messages.tsrSignDetected, { limit: 60, unit: 'km/hr' })
 */
export const en = {
  common: {
    appName: 'RYDECAM',
    appNameTitle: 'RydeCam',
    packageName: 'com.rydecam.app',
    proBadge: 'PRO',
    freeBadge: 'Free',
    activeBadge: 'ACTIVE',
    close: 'Close',
    cancel: 'Cancel',
    reset: 'RESET',
    auto: 'AUTO',
    fallback: 'FALLBACK',
    kmh: 'km/hr',
    mph: 'm/hr',
    kmhUpper: 'KM/HR',
    mphUpper: 'M/HR',
    km: 'km',
    miles: 'miles',
    kmUpper: 'KM',
    miUpper: 'MI',
    mi: 'mi',
    mb: 'MB',
    gb: 'GB',
    unknownSpeed: '--',
    appIconAlt: 'RydeCam App Icon',
    proIconAlt: 'RydeCam Pro Icon',
    comingSoon: 'Coming soon',
    enabled: 'ON',
    disabled: 'OFF',
    defaultFreeBadge: 'Default / Free',
    lockedBadge: 'LOCKED'
  },

  messages: {
    // {g}: peak shock force formatted to 1 decimal place (e.g., "2.8")
    realDeviceImpact: 'Real Device G-Sensor Impact ({g}G)',
    // {label}: incident cause/name (e.g., "Collision Impact Shock (3.4G)")
    incidentBufferLocked: '{label} — 60s Pre-Buffer & 30s Post-Buffer Locked!',
    manualLockTriggered: 'Manual Lock Triggered — Preceding 60s footage preserved!',
    // {limit}: numeric speed limit (e.g., 60); {unit}: speed unit label ("km/hr" or "m/hr")
    tsrSignDetected: 'TSR: Road Sign Detected ({limit} {unit})',
    // {limit}: numeric speed limit (e.g., 50); {unit}: speed unit label ("km/hr" or "m/hr")
    speedLimitSet: 'Speed Limit set to {limit} {unit}'
  },

  hud: {
    rec: 'REC',
    standby: 'STANDBY',
    driveLeftShort: 'DRIVE L',
    driveRightShort: 'DRIVE R',
    driveSideRhdTitle: 'Car: Right-Hand Drive (Driver Right). Click to switch to Left-Hand Drive.',
    driveSideLhdTitle: 'Car: Left-Hand Drive (Driver Left). Click to switch to Right-Hand Drive.',
    trafficLeftTitle: 'Traffic: Drive on the Left. Click to switch to Drive on the Right.',
    trafficRightTitle: 'Traffic: Drive on the Right. Click to switch to Drive on the Left.',
    // {mode}: active theme label ("Day" or "Night"); {zoneId}: IANA timezone (e.g., "America/Los_Angeles")
    nightAutoFallbackTitle:
      'Automatic ({mode}): 06:00 / 18:00 fallback schedule ({zoneId}). Click to cycle: Auto -> Always Night -> Always Day.',
    // {zoneId}: IANA timezone (e.g., "Arctic/Longyearbyen")
    nightAutoPolarDayTitle: 'Automatic (Day): Midnight sun ({zoneId}). Click to cycle.',
    // {zoneId}: IANA timezone (e.g., "Arctic/Longyearbyen")
    nightAutoPolarNightTitle: 'Automatic (Night): Polar night ({zoneId}). Click to cycle.',
    // {mode}: active theme label ("Day" or "Night"); {sunrise}/{sunset}: local HH:MM times; {zoneId}: IANA timezone
    nightAutoSolarTitle:
      'Automatic ({mode}): Sunrise {sunrise} · Sunset {sunset} ({zoneId}). Click to cycle.',
    nightManualNightTitle: 'Always Night Mode (Manual). Click to switch to Always Day.',
    nightManualDayTitle: 'Always Day Mode (Manual). Click to switch to Automatic.',
    modeNight: 'Night',
    modeDay: 'Day',
    autoNightLabel: 'AUTO NIGHT',
    autoDayLabel: 'AUTO DAY',
    autoNightFallbackLabel: 'AUTO NIGHT • 06/18',
    autoDayFallbackLabel: 'AUTO DAY • 06/18',
    nightLabel: 'NIGHT',
    dayLabel: 'DAY',
    // {resolution}: selected video resolution tag ("1080p" or "4K")
    resolutionFps: '{resolution} 30FPS',
    audioOn: 'AUDIO',
    audioMute: 'MUTE',
    audioOnTitle: 'Audio Recording ON',
    audioMutedTitle: 'Audio Muted',
    // {level}: battery percentage integer (0–100)
    powerChargingTitle: 'Connected to power: Battery {level}% and charging. Click to toggle power.',
    // {level}: battery percentage integer (0–100)
    powerBatteryTitle: 'Running on battery: {level}% remaining. Click to simulate 12V power.',
    chargingBadge: 'CHG',
    batteryBadge: 'BAT',
    tempNormal: '36°C NORMAL',
    storageLabel: 'STORAGE:',
    // {used}: storage used in GB (e.g., "2.4"); {quota}: configured quota limit in GB (8, 16, 32, or 64)
    storageUsage: '{used} / {quota} GB',
    fifoAutoRotate: 'FIFO AUTO-ROTATE',
    estRemainingLabel: 'EST. REMAINING:',
    // {hours}: estimated whole hours remaining; {minutes}: remaining minutes (0–59)
    estRemainingValue: '~{hours}h {minutes}m',
    incidentPreserved: 'INCIDENT PRESERVED',
    overspeedWarning: 'OVERSPEED WARNING • SLOW DOWN',
    // {amount}: speed over the limit; {unit}: speed unit ("km/hr" or "m/hr"); {limit}: posted speed limit
    overspeedMargin: '+{amount} {unit} over limit ({limit} {unit})',
    muteChimeTitle: 'Mute alert chime',
    unmuteChimeTitle: 'Unmute alert chime',
    beepOn: 'BEEP ON',
    muted: 'MUTED',
    // {unit}: current active speed unit label ("km/hr" or "m/hr")
    toggleSpeedUnitTitle: 'Click to switch between km/hr and m/hr (Currently {unit})',
    speedSignTitle: 'TSR Optical Speed Limit Sign (Click to cycle speed limit)',
    limitLabel: 'LIMIT',
    tsrAiBadge: 'TSR AI',
    tripDistanceLabel: 'TRIP DISTANCE:',
    resetTripTitle: 'Reset trip odometer',
    // {unit}: active uppercase speed unit label ("KM/HR" or "M/HR")
    unitButton: 'Unit: {unit}',
    unitButtonTitle: 'Toggle between km/hr and m/hr',
    gpsLocked: 'GPS LOCKED',
    searchingGps: 'SEARCHING GPS',
    // {lat}/{lng}: formatted GPS coordinates in decimal degrees (e.g., "37.7749", "-122.4194")
    coordsFormat: 'LAT: {lat}° • LNG: {lng}°',
    gForceLabel: 'G-FORCE:',
    // {value}: current accelerometer G-force formatted to 2 decimals (e.g., "1.02")
    gForceValue: '{value} G',
    solarLabel: 'SOLAR:',
    solarNight: 'NIGHT',
    solarDay: 'DAY',
    testSensorsLabel: 'TEST SENSORS:',
    potholeBtn: 'Pothole (1.2G)',
    potholeIncidentLabel: 'Speed Bump / Pothole (1.2G - Filtered)',
    hardBrakeBtn: 'Hard Brake (2.0G)',
    hardBrakeIncidentLabel: 'Hard Emergency Braking (2.0G)',
    crashBtn: 'Crash Impact (3.4G)',
    crashIncidentLabel: 'Collision Impact Shock (3.4G)',
    dockNav: 'NAV',
    dockNavTitle: 'Navigation (Coming soon)',
    dockLock: 'LOCK',
    dockLockTitle: 'Immediately lock the last 60 seconds leading to now and preserve footage',
    dockRecordStartTitle: 'Start Continuous Recording',
    dockRecordStopTitle: 'Stop Recording',
    dockClips: 'CLIPS',
    dockClipsTitle: 'Saved Clips & Protected Incidents',
    dockSettings: 'SETTINGS',
    dockSettingsTitle: 'RydeCam Settings',
    androidExplorerBtn: 'Android Studio Code & ZIP',
    testRunnerBtn: 'Run FIFO & Buffer Tests',
    carRhdLabel: 'Car: RHD (Right)',
    carLhdLabel: 'Car: LHD (Left)',
    roadDriveLeftLabel: 'Road: Drive Left',
    roadDriveRightLabel: 'Road: Drive Right',
    stopDialogTitle: 'Stop RydeCam Recording?',
    stopDialogBody:
      'Continuous RydeCam coverage will pause. Road incidents and collision shocks will not be automatically preserved while stopped.',
    stopDialogKeep: 'Keep Recording',
    stopDialogConfirm: 'Stop Recording'
  },

  roadCanvas: {
    cameraApiUnavailable: 'Camera API not available in this browser environment',
    cameraPermissionDenied: 'Camera permission denied. Using high-fidelity road simulation.',
    cameraAccessError: 'Unable to access camera.',
    usingCamera: 'Using Camera',
    useRoadSim: 'Road Sim (Click for Cam)',
    toggleCameraTitle: 'Switch between Real Webcam and Highway Simulation',
    cabinDualCamTitle: 'CABIN DUAL CAM',
    frontCameraStream: 'Front Camera Stream',
    frontCameraSub: '1080p Cabin Active',
    opticalTsrActive: 'OPTICAL TSR SIGN RECOGNITION ACTIVE',
    tsrScanRegion: 'TSR SCAN REGION',
    // {limit}: numeric speed limit detected on the simulated sign (e.g., 65)
    tsrBoxTag: 'TSR: {limit} (98%)',
    osdKeepLeft: 'KEEP-L',
    osdKeepRight: 'KEEP-R',
    // {limit}: numeric speed limit shown on the video watermark (e.g., 65)
    osdLimit: ' • LIMIT: {limit}',
    // {level}: battery percent (0–100); {charging}: osdChargingShort string when plugged in, or empty ""
    osdBattery: ' • BAT: {level}%{charging}',
    osdChargingShort: ' ⚡ CHG',
    // {driveSide}: "LHD" or "RHD"; {laneRule}: osdKeepLeft or osdKeepRight; {speed}: e.g., "62 km/hr";
    // {limit}: pre-formatted osdLimit or ""; {trip}: e.g., "12.4 km"; {bat}: pre-formatted osdBattery or ""
    osdLine: 'RYDECAM • {driveSide} · {laneRule} • {speed}{limit} • TRIP: {trip}{bat} • 37.7749°N 122.4194°W',
    // {driveSide}: "LHD" or "RHD"; {laneRule}: osdKeepLeft or osdKeepRight; {speed}: e.g., "62 km/hr";
    // {limit}: pre-formatted osdLimit or ""; {bat}: pre-formatted osdBattery or ""
    osdLiveLine: 'RYDECAM LIVE • {driveSide} · {laneRule} • {speed}{limit}{bat}'
  },

  settings: {
    title: 'RYDECAM SETTINGS',
    subtitle: 'Automotive recording policies, quotas, and sensor calibration',
    proUnlockedTitle: 'RYDECAM PRO UNLOCKED',
    proUpgradeTitle: 'UPGRADE TO RYDECAM PRO',
    proUnlockedDesc: '64 GB Quota, 4K UHD, and Front Cabin Dual-Camera recording active',
    proUpgradeDesc: 'Unlock 64GB storage quota, 4K Ultra HD video, and dual cabin recording',
    managePlanBtn: 'Manage Plan',
    unlockProBtn: 'Unlock Pro',
    storageHeading: 'Storage Quota (FIFO Auto-Deletion)',
    storageDesc:
      'When logical quota is reached, the oldest eligible unprotected recordings are deleted first. Protected incident clips are never deleted.',
    quotaEstimate64: '~8+ hours road time',
    quotaEstimate8: '~1 hour',
    quotaEstimate16: '~2 hours',
    quotaEstimate32: '~4 hours',
    videoResolutionHeading: 'Video Resolution',
    res1080pTitle: '1080p Full HD (30 FPS)',
    res1080pDesc: 'Recommended for low battery drain, optimal temperature, and sustained reliability.',
    res4kTitle: '4K Ultra HD (3840×2160)',
    res4kDesc: 'Crisp license-plate detail; queries device camera HAL for hardware encoder support.',
    dualCameraHeading: 'Dual Camera configuration',
    dualCameraTitle: 'Dual Cabin / Front Camera',
    dualCameraDesc: 'Simultaneous road and interior cabin selfie recording on supported concurrent cameras.',
    collisionHeading: 'G-Sensor Collision Detection & Rolling 60s Buffer',
    collisionDesc:
      'Isolates vehicle shocks using gravity filtering. On impact, retains the previous 60 seconds and 30 seconds post-event to protected storage.',
    enableCollisionTitle: 'Enable Collision Monitoring',
    enableCollisionDesc: 'Continuously monitors accelerometer vectors',
    shockSensitivityLabel: 'Shock Trigger Sensitivity:',
    sensHighLabel: 'High (1.5G)',
    sensHighDesc: 'Firm road shocks and potholes',
    sensMediumLabel: 'Medium (2.4G)',
    sensMediumDesc: 'Standard collision',
    sensLowLabel: 'Low (3.2G)',
    sensLowDesc: 'Heavy impacts only',
    speedUnitsTitle: 'Speed & Distance Units',
    speedUnitsDesc: 'Telemetry on HUD, video watermarks & trip odometer',
    distanceKm: 'Distance: km',
    distanceMiles: 'Distance: miles',
    orientationHeading: 'Vehicle Steering & Road Traffic Orientation',
    // {drive}: rhdCarShort or lhdCarShort; {traffic}: driveLeftShort or driveRightShort
    orientationSummary: '{drive} · {traffic}',
    rhdCarShort: 'RHD Car',
    lhdCarShort: 'LHD Car',
    driveLeftShort: 'Drive Left',
    driveRightShort: 'Drive Right',
    driveSideTitle: 'Car Steering Position (Cockpit Ergonomics)',
    driveSideDesc: "Moves HUD primary buttons (NAV, LOCK) and top bar status to the driver's seat side.",
    lhdTitle: 'Left-Hand Drive (LHD)',
    lhdDesc: 'Steering wheel & controls on Left',
    rhdTitle: 'Right-Hand Drive (RHD)',
    rhdDesc: 'Steering wheel & controls on Right',
    trafficSideTitle: 'Road Traffic Side (Lanes & Signs)',
    trafficSideDesc: 'Adapt roadside TSR speed signs and route guidance.',
    trafficRightTitle: 'Drive on the Right',
    trafficRightDesc: 'Keep Right · Signs on Right (US, EU, CA)',
    trafficLeftTitle: 'Drive on the Left',
    trafficLeftDesc: 'Keep Left · Signs on Left (UK, JP, AU, IN)',
    tsrHeading: 'Traffic Sign Recognition (TSR) & Speed Limit Alerts',
    tsrDesc:
      'Optical sign recognition identifies roadside speed limits. When your vehicle exceeds the posted limit, RydeCam warns you visually on the speedometer and plays acoustic alert chimes.',
    acousticBeepTitle: 'Acoustic Warning Beeps',
    acousticBeepDesc: 'Play dual-tone alert chime above the speed limit',
    testChimeBtn: 'Test Chime',
    testChimePlaying: 'Playing…',
    testChimeUnavailable: 'Audio unavailable',
    testChimeTitle: 'Test the automotive warning chime',
    toleranceLabel: 'Alert Sensitivity & Tolerance Threshold',
    toleranceStrict: 'Strict (+0)',
    toleranceStrictDesc: 'Instant alert',
    // {val}: tolerance offset integer (e.g., 5 or 10); {unit}: speed unit ("km/hr" or "m/hr")
    tolerancePlus: '+{val} {unit}',
    toleranceStandardDesc: 'Standard buffer',
    toleranceHighwayDesc: 'Highway buffer',
    dayNightHeading: 'Day / Night Mode',
    // {mode}: uppercase current mode ("NIGHT" or "DAY")
    dayNightAutoBadge: 'AUTO ({mode})',
    dayNightAlwaysNightBadge: 'ALWAYS NIGHT',
    dayNightAlwaysDayBadge: 'ALWAYS DAY',
    dayNightDesc:
      'Automatically switches to Day Mode at sunrise and Night Mode at sunset using your geographic location, local date, and timezone. Switching themes never interrupts recording, camera preview, or GPS tracking.',
    dayNightAutoLabel: 'Automatic',
    dayNightAutoSub: 'Sunrise to sunset',
    dayNightAlwaysDayLabel: 'Always Day',
    dayNightAlwaysDaySub: 'High brightness',
    dayNightAlwaysNightLabel: 'Always Night',
    dayNightAlwaysNightSub: 'Anti-glare amber',
    // {zoneId}: IANA timezone (e.g., "America/New_York")
    solarFallbackSchedule: 'Fallback schedule: 06:00 / 18:00 ({zoneId})',
    // {zoneId}: IANA timezone (e.g., "Arctic/Longyearbyen")
    solarPolarDay: 'Midnight sun — continuous daylight ({zoneId})',
    // {zoneId}: IANA timezone (e.g., "Arctic/Longyearbyen")
    solarPolarNight: 'Polar night — continuous darkness ({zoneId})',
    // {sunrise}/{sunset}: local HH:MM times; {zoneId}: IANA timezone
    solarNormalSchedule: 'Sunrise {sunrise} · Sunset {sunset} ({zoneId})',
    solarNoPermissionBody:
      'Location permission is unavailable. Using the local 06:00–18:00 fallback schedule until location access is enabled.',
    solarEnableLocationBtn: 'Enable Location Access',
    solarNoLocationBody:
      'Waiting for your first location coordinate. Temporarily using the local 06:00–18:00 fallback schedule until a coordinate arrives.',
    solarFetchLocationBtn: 'Fetch Location',
    // {date}: local ISO date string (YYYY-MM-DD) used for solar calculation
    solarActiveBody: 'Calculated from device location, local date ({date}), and timezone.',
    solarManualDayBody: 'Manual override: Always Day Mode is active.',
    solarManualNightBody: 'Manual override: Always Night Mode is active.',
    audioTitle: 'Record Cabin Audio',
    audioDesc: 'Microphone permission requested only when enabled. Disabled by default for privacy.',
    sandboxLabel: 'Developer Testing Sandbox:',
    sandboxSimulateFree: 'Simulate Free Tier',
    sandboxSimulatePro: 'Simulate Google Play Pro Unlock'
  },

  gallery: {
    title: 'RYDECAM ARCHIVE',
    // {used}: storage used in GB (e.g., "1.8"); {quota}: quota limit in GB (8, 16, 32, or 64)
    subtitle: 'FIFO automatic rotation: {used} / {quota} GB used',
    addTestSegment: 'Add Test Segment',
    addTestSegmentTitle: 'Add a 280MB simulated 2-min clip to test FIFO eviction',
    tabNormal: 'Normal Footage',
    tabProtected: 'Protected Incidents',
    emptyNormalTitle: 'No normal recordings found.',
    emptyProtectedTitle: 'No protected incidents.',
    emptyNormalBody: 'Clips are saved in 2-minute segments while continuous recording is active.',
    emptyProtectedBody: 'G-sensor impact shocks and manual driver locks are safeguarded here.',
    // {fileName}: MP4 filename (e.g., "RYDECAM_20261225_000100.mp4")
    playClipTitle: 'Play {fileName}',
    // {value}: formatted peak speed with unit (e.g., "84 km/hr")
    peakLabel: 'Peak: {value}',
    // {value}: formatted trip distance with unit (e.g., "2.3 km")
    distLabel: 'Dist: {value}',
    // {reason}: human-readable trigger description for a locked incident clip
    triggerLabel: 'Trigger: {reason}',
    unlockTitle: 'Unlock (Eligible for FIFO deletion)',
    lockTitle: 'Lock & Protect from FIFO',
    protectedBtn: 'Protected',
    lockBtn: 'Lock',
    playBtnTitle: 'Play Video',
    deleteBtnTitle: 'Delete Clip',
    deleteProtectedTitle: 'Delete Protected Incident Clip?',
    deleteNormalTitle: 'Delete Recording?',
    deleteProtectedBody:
      'CRITICAL: This footage was locked due to an impact event or manual driver command. Deleting will permanently remove it from the storage quota.',
    deleteNormalBody: 'Permanently remove this recording file from device storage?',
    deleteConfirmBtn: 'Delete Clip'
  },

  player: {
    // {date}: formatted recording timestamp; {duration}: clip length in seconds; {resolution}: e.g., "1080p" or "4K"
    recordedMeta: 'Recorded {date} • {duration}s • {resolution}',
    closeAria: 'Close player',
    replayAria: 'Replay clip',
    playAria: 'Play clip',
    pauseAria: 'Pause',
    seekAria: 'Seek timeline',
    // {speed}: formatted speed value with unit (e.g., "65 km/hr")
    speedLabel: 'SPEED: {speed}',
    // {dist}: formatted distance value with unit (e.g., "1.4 km")
    distLabel: '• DIST: {dist}',
    // {lat}/{lng}: latitude and longitude coordinates formatted to 4 decimals
    gpsLabel: '• GPS: {lat}, {lng}',
    simulatedReplay: 'SIMULATED REPLAY',
    paused: 'PAUSED',
    // {resolution}: video resolution tag (e.g., "1080p" or "4K")
    codecInfo: 'H.264 • {resolution} • 18.5 Mbps',
    speedTooltip: 'Change playback speed',
    unmuteTooltip: 'Unmute audio',
    muteTooltip: 'Mute audio',
    // {sizeMb}: clip file size in megabytes formatted to 1 decimal (e.g., "245.3")
    containerInfo: '{sizeMb} MB MP4 Container',
    sharePrepared: 'Intent.ACTION_SEND prepared!',
    shareBtn: 'Share Clip'
  },

  paywall: {
    title: 'RYDECAM PRO',
    subtitle: 'Automotive Dashcam Subscription',
    featureQuotaTitle: '64 GB High-Capacity Quota',
    featureQuotaDesc: 'Over 8 hours of road footage before FIFO auto-deletion kicks in.',
    feature4kTitle: '4K Ultra HD Dashcam Encoding',
    feature4kDesc: 'High-bitrate sensor resolution for crisp license-plate readability.',
    featureDualTitle: 'Dual Cabin + Road Recording',
    featureDualDesc: 'Simultaneous front selfie interior & road video streams.',
    annualBadge: 'Save 17%',
    annualPrice: '$20',
    annualPeriod: '/ yr',
    annualSub: '$1.67/mo • auto-renews yearly',
    monthlyBadge: 'Monthly',
    monthlyPrice: '$2',
    monthlyPeriod: '/ mo',
    monthlySub: 'Auto-renews monthly',
    autoRenewNotice: 'Renewed automatically until canceled in Google Play Store.',
    proActiveCta: 'PRO ALREADY ACTIVE',
    // {price}: localized/selected price tag (annualPriceTag or monthlyPriceTag, e.g., "$20/YEAR")
    startCta: 'START SUBSCRIPTION ({price})',
    annualPriceTag: '$20/YEAR',
    monthlyPriceTag: '$2/MONTH',
    restoreBtn: 'Restore Purchases',
    restoreSuccess: 'Google Play Billing: Subscription active. Entitlements refreshed.',
    cancelAnytime: 'Cancel anytime in Play Store'
  },

  testRunner: {
    title: 'RYDECAM AUTOMATED VERIFICATION SUITE',
    allPassingBadge: 'ALL 6 PASSING',
    subtitle: 'Verifies Section 7 requirements: FIFO Quota, 60s Buffer, Debounce, & Billing',
    executingBtn: 'Executing...',
    runAllBtn: 'Run All Tests',
    idleBadge: 'IDLE',
    passBadge: 'PASS',
    failBadge: 'FAIL',
    targetPlatform: 'Target Platform: Android 8.0+ (API 26 to 35)',
    // {passed}: count of passing tests; {total}: total number of automated tests
    passedSummary: '{passed} / {total} Tests Passed',
    defaultVerified: 'Assertion verified successfully.',
    categories: {
      storageFifo: 'Storage FIFO',
      incidentBuffer: 'Incident Buffer',
      billing: 'Billing',
      gps: 'GPS'
    },
    cases: {
      fifoOldestName: 'Storage Quota FIFO Purging',
      fifoOldestDesc:
        'Verifies that oldest unprotected recording segment is pruned first when quota capacity is reached.',
      // {gb}: remaining storage size in GB after FIFO pruning (e.g., "7.6")
      fifoOldestMsg: 'FIFO pruned excess files. Storage at {gb} GB within 8 GB quota.',
      protectedRetentionName: 'Protected Incident File Retention',
      protectedRetentionDesc:
        'Verifies that protected incident clips are NEVER deleted by FIFO cleanup, even under critical quota pressure.',
      // {count}: number of protected incident clips kept intact
      protectedRetentionMsg: 'Protected clips ({count}) completely safeguarded from FIFO eviction.',
      rollingPrebufferName: 'Rolling 60s Pre-Event Buffer Retention',
      rollingPrebufferDesc:
        'Verifies that when an incident is triggered, all segments spanning the preceding 60 seconds are identified and marked protected.',
      // {id}: generated incident identifier (e.g., "inc_123456")
      rollingPrebufferMsg: 'Incident {id} registered with 60s pre-buffer and 30s post-buffer.',
      duplicateDebounceName: 'Duplicate Shock Trigger Debounce (10s)',
      duplicateDebounceDesc:
        'Verifies that continuous vibrations or shocks within 10 seconds of a primary impact are debounced to avoid clip flooding.',
      duplicateDebounceMsg: 'Second trigger at +2s successfully suppressed by 10s cooldown guard.',
      billingEntitlementsName: 'Google Play Billing Entitlement State Machine',
      billingEntitlementsDesc:
        'Verifies 64GB quota, 4K resolution, and dual camera locks correspond strictly to verified Play Store purchases.',
      billingEntitlementsMsg:
        'Play Billing KTX entitlement mapper verified: Pro tier strictly guards 64GB, 4K, and dual camera.',
      gpsStalenessName: 'GPS Tunnel Staleness Watchdog',
      gpsStalenessDesc:
        'Verifies that location updates older than 4.0 seconds are flagged as stale and speed is displayed as "--".',
      gpsStalenessMsg: 'GPS reading from 5.0s ago correctly evaluated as stale (> 4s timeout).'
    }
  },

  projectExplorer: {
    title: 'RYDECAM NATIVE ANDROID CODEBASE',
    stackBadge: 'Kotlin + Compose + Room',
    subtitlePrefix: 'Application ID:',
    subtitleMiddle: '• Root Project:',
    subtitleSuffix: '• Complete native Gradle package',
    bundlingBtn: 'Bundling...',
    downloadZipBtn: 'Download Project (.ZIP)',
    // {count}: total number of bundled Android source files
    tabFiles: 'Source Code Explorer ({count} files)',
    tabArchitecture: 'Architecture & Permissions',
    tabChecklist: 'Physical Device Test Checklist',
    // {count}: total number of bundled Android source files
    filterPlaceholder: 'Filter {count} project files...',
    // {count}: number of files matching the current search filter
    projectFilesHeading: 'PROJECT FILES ({count})',
    copiedBtn: 'Copied!',
    copyCodeBtn: 'Copy Code',
    archHeading: 'Clean Architecture & Subsystem Boundaries',
    archDesc:
      'RydeCam decouples video acquisition, foreground service lifecycle, sensor heuristics, storage management, and UI into testable layers:',
    archCards: [
      {
        title: 'camera / recording',
        desc: 'Manages CameraX recorder, MediaCodec hardware encoding, and foreground service with Partial WakeLock.'
      },
      {
        title: 'storage (StorageQuotaManager)',
        desc: 'Enforces logical quotas (8/16/32/64GB) via FIFO pruning of oldest unprotected segments while strictly safeguarding incident files.'
      },
      {
        title: 'incident (GSensorIncidentDetector)',
        desc: 'Low-pass filters gravity (1.0G) and isolates dynamic collision shockwaves (2.4G–3.2G) with 10s debounce lockout.'
      },
      {
        title: 'location',
        desc: 'Fused Location speed calculation with accuracy filtering and tunnel staleness guards.'
      }
    ],
    permissionsHeading: 'Android Permissions & Minimum SDK',
    permissionsMinSdkLabel: 'minSdk = 26',
    permissionsMinSdkDesc: '(Android 8.0 Oreo - required for foreground notification channels & CameraX)',
    permissionsTargetSdkLabel: 'targetSdk = 35',
    permissionsTargetSdkDesc: '(Android 15)',
    permissionsList: [
      '• android.permission.CAMERA',
      '• android.permission.RECORD_AUDIO (opt-in cabin audio)',
      '• android.permission.ACCESS_FINE_LOCATION',
      '• android.permission.FOREGROUND_SERVICE_CAMERA',
      '• android.permission.FOREGROUND_SERVICE_LOCATION',
      '• android.permission.WAKE_LOCK (PARTIAL_WAKE_LOCK to allow screen-off recording)'
    ],
    checklistHeading: 'Physical Device Quality Assurance Checklist',
    checklistDesc: 'Required physical testing matrix as specified in Product Specification Section 7 & 8:',
    checklistItems: [
      {
        title: 'Concurrent Dual-Camera HAL Support',
        desc: 'Inspect CameraManager.concurrentCameraIds on target Android phone to ensure simultaneous front and rear video streaming does not trigger resource contention.'
      },
      {
        title: 'Sustained Windscreen Thermal Dissipation',
        desc: 'Mount phone on vehicle windscreen in direct sunlight for 60 minutes. Monitor battery temperature and ensure thermal state does not throttle encoding.'
      },
      {
        title: 'G-Sensor Road Vibration vs Crash Calibration',
        desc: 'Drive on cobblestones, speed bumps, and railway crossings. Confirm debounce filter does not trigger false positive incident locks for normal bumps.'
      },
      {
        title: 'Screen-Off Continuous Recording Continuity',
        desc: 'Lock the device screen. Verify DashcamRecordingService continues writing segments in background via PARTIAL_WAKE_LOCK without OEM killer termination.'
      },
      {
        title: 'Tunnel GPS Signal Loss Watchdog',
        desc: 'Drive through an underpass or tunnel. Verify HUD speed displays "--" and staleness watchdog prevents displaying stale velocity.'
      },
      {
        title: 'FIFO Quota Edge Case: Protected Overflow',
        desc: 'Lock enough clips that protected footage fills the quota. Verify that the app halts gracefully and warns the driver rather than corrupting files.'
      }
    ]
  },

  storageAlert: {
    title: 'Not Enough Free Storage',
    closeAria: 'Close storage warning',
    // {quota}: selected storage quota in GB (e.g., 16); {available}: formatted available space (e.g., "9.4 GB")
    body: 'Your selected recording quota is {quota} GB, but only {available} is currently available.',
    // {used}: formatted space already occupied by RydeCam recordings (e.g., "1.1 GB")
    existingRecordings: 'Existing RydeCam recordings: {used}',
    // {shortfall}: formatted extra space required including the 500 MB safety margin (e.g., "5.9 GB")
    recommendation:
      'Please clean up at least {shortfall} of storage (or lower your quota in Settings) to make the full selected storage quota available. Until then, RydeCam will only use the space that is currently available.',
    statSelectedLabel: 'Selected Quota',
    statAvailableLabel: 'Available Space',
    statShortfallLabel: 'Free Up Needed',
    // {quota}: selected storage quota in GB (e.g., 16)
    quotaValue: '{quota} GB',
    openClipsBtn: 'Open Clips',
    openSettingsBtn: 'Settings',
    closeBtn: 'Close'
  },

  about: {
    settingsEntryTitle: 'About RydeCam',
    settingsEntrySubtitle: 'App version, features, developer, and legal information',
    title: 'ABOUT RYDECAM',
    backAria: 'Back',
    tagline: 'Your journey. Recorded.',
    description:
      'RydeCam is a dashcam application designed to help you record your journeys, manage important driving footage, and access convenient navigation features while on the road.',
    // {version}: semantic version read dynamically from package.json (e.g., "0.1.0")
    versionOnly: 'Version {version}',
    // {version}: semantic version (e.g., "0.1.0"); {build}: build number (e.g., "1")
    versionWithBuild: 'Version {version} ({build})',
    featuresHeading: 'Key Features',
    features: {
      recording: 'Dashcam video recording',
      gps: 'GPS-based journey information',
      segmentation: 'Automatic video segmentation',
      dayNight: 'Day and night display modes',
      storage: 'Recording storage and management'
    },
    developerHeading: 'Developer',
    // {name}: developer full name
    developerLabel: 'Developer: {name}',
    developerName: 'Subhabrata Mukhuti',
    legalHeading: 'Legal & Information',
    privacyPolicy: 'Privacy Policy',
    privacyPolicyUrl: '/legal/privacy-policy.en.html',
    privacyPolicyTitle: 'PRIVACY POLICY',
    privacyPolicySubtitle: 'Bundled offline document · English (Default)',
    termsOfUse: 'Terms of Use',
    openSourceLicences: 'Open-source Licenses',
    comingSoon: 'Coming Soon',
    licencesTitle: 'OPEN-SOURCE LICENSES',
    licencesSubtitle: 'Third-party libraries bundled with the RydeCam companion app',
    licenceNames: {
      mit: 'MIT License',
      isc: 'ISC License',
      apache2: 'Apache License 2.0',
      jszip: 'MIT OR GPL-3.0-or-later'
    },
    copyright: '© 2026 Subhabrata Mukhuti. All rights reserved.'
  }
} as const;

type WidenStrings<T> = T extends string
  ? string
  : T extends readonly (infer U)[]
    ? readonly WidenStrings<U>[]
    : { [K in keyof T]: WidenStrings<T[K]> };

export type TranslationDictionary = WidenStrings<typeof en>;
