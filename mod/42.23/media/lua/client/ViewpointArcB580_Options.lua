-- Bridges Viewpoint 0.1.7 Addon settings (media/viewpoint/addons/intel-arc-fix/settings.properties)
-- to the ZombieBuddy Java bridge (ArcB580Bridge) live at runtime.

local ADDON = "intel-arc-fix"
local POLL_MS = 500
local lastPoll = 0
local ticksLeft = 0
local loggedSource = false

local function nowMs()
    if getTimestampMs then
        local ok, v = pcall(getTimestampMs)
        if ok and v then return v end
    end
    return 0
end

local last = {}

local function readSetting(key)
    local addons = Viewpoint and Viewpoint.Addons
    if not (addons and addons.setting) then
        return false, nil
    end
    local ok, v = pcall(addons.setting, ADDON, key)
    if not ok then
        return false, nil
    end
    return true, v
end

local function syncToJava()
    local b = ArcB580Bridge
    if not b then return end
    local okEnabled, rawEnabled = readSetting("enabled")
    if not okEnabled or rawEnabled == nil then return end

    local nextVals = { enabled = (rawEnabled == true) }
    local boolKeys = {
        "intelOnly", "suppressWarning", "corpseNpeFix",
        "frameStreamSync", "shadowBarriers", "carLampBarriers", "skyCloudBarriers",
        "worldBarriers", "postBarriers", "computeBarriers", "disableFrameBetween",
        "epipolarFix", "tessellationFix", "modelSkinFix",
        "debugLog", "dumpReport"
    }
    for i = 1, #boolKeys do
        local key = boolKeys[i]
        local ok, v = readSetting(key)
        if not ok then return end
        if v ~= nil then
            nextVals[key] = (v == true)
        else
            nextVals[key] = last[key]
        end
    end

    local okRing, rawRing = readSetting("ringSizeMiB")
    if not okRing then return end
    local ringVal = rawRing ~= nil and tonumber(rawRing) or nil
    nextVals.ringSizeMiB = ringVal or last.ringSizeMiB

    local okMode, mode = readSetting("alchemistIndirectMode")
    if not okMode then return end
    local okVehicle, vehicle = readSetting("alchemistVehicleShader")
    if not okVehicle then return end

    local okScope, rawScope = readSetting("debugScope")
    if not okScope then return end
    nextVals.debugScope = rawScope ~= nil and tostring(rawScope) or last.debugScope

    local okInterval, rawInterval = readSetting("debugIntervalSec")
    if not okInterval then return end
    local intervalVal = rawInterval ~= nil and tonumber(rawInterval) or nil
    nextVals.debugIntervalSec = intervalVal or last.debugIntervalSec

    for k, v in pairs(nextVals) do
        last[k] = v
    end

    local applied, failed = false, false
    local function apply(setter, ...)
        if pcall(setter, ...) then applied = true else failed = true end
    end

    if last.enabled ~= nil and last.intelOnly ~= nil
            and last.suppressWarning ~= nil and last.corpseNpeFix ~= nil then
        apply(b.setGeneral,
            last.enabled,
            last.intelOnly,
            last.suppressWarning,
            last.corpseNpeFix)
    end

    if last.frameStreamSync ~= nil and last.ringSizeMiB ~= nil
            and last.shadowBarriers ~= nil and last.carLampBarriers ~= nil
            and last.skyCloudBarriers ~= nil and last.worldBarriers ~= nil
            and last.postBarriers ~= nil then
        apply(b.setBarriers,
            last.frameStreamSync,
            last.ringSizeMiB,
            last.shadowBarriers,
            last.carLampBarriers,
            last.skyCloudBarriers,
            last.worldBarriers,
            last.postBarriers)
    end

    if b.setAlchemistIndirectMode and mode ~= nil then
        apply(b.setAlchemistIndirectMode, mode)
    end
    if b.setAlchemistVehicleShader and vehicle ~= nil then
        apply(b.setAlchemistVehicleShader, vehicle)
    end
    if b.setComputeBarriers and last.computeBarriers ~= nil then
        apply(b.setComputeBarriers, last.computeBarriers)
    end
    if b.setDisableFrameBetween and last.disableFrameBetween ~= nil then
        apply(b.setDisableFrameBetween, last.disableFrameBetween)
    end

    if last.epipolarFix ~= nil and last.tessellationFix ~= nil
            and last.modelSkinFix ~= nil then
        apply(b.setShaders,
            last.epipolarFix,
            last.tessellationFix,
            last.modelSkinFix)
    end

    if last.debugLog ~= nil and last.debugScope ~= nil
            and last.debugIntervalSec ~= nil then
        apply(b.setDiagnostics,
            last.debugLog,
            last.debugScope,
            last.debugIntervalSec,
            last.dumpReport == true)
    end

    if applied and not failed and not loggedSource then
        loggedSource = true
        print("[Viewpoint ArcB580] Linked to Viewpoint Addon settings page (" .. ADDON .. ")")
    end
end

local function onTick()
    local t = nowMs()
    if t > 0 then
        ticksLeft = 0
        if (t - lastPoll) < POLL_MS then return end
    elseif ticksLeft > 0 then
        ticksLeft = ticksLeft - 1
        return
    else
        ticksLeft = 29
    end
    lastPoll = t
    syncToJava()
end

if Events then
    if Events.OnGameBoot then Events.OnGameBoot.Add(syncToJava) end
    if Events.OnMainMenuEnter then Events.OnMainMenuEnter.Add(syncToJava) end
    if Events.OnFETick then Events.OnFETick.Add(onTick) end
    if Events.OnTickEvenPaused then
        Events.OnTickEvenPaused.Add(onTick)
    elseif Events.OnTick then
        Events.OnTick.Add(onTick)
    end
end
