-- Bridges Viewpoint 0.1.7 Addon settings (media/viewpoint/addons/intel-arc-fix/settings.properties)
-- to the ZombieBuddy Java bridge (ArcB580Bridge) live at runtime.

local ADDON = "intel-arc-fix"
local POLL_MS = 500
local lastPoll = 0
local loggedSource = false

local function nowMs()
    if getTimestampMs then
        local ok, v = pcall(getTimestampMs)
        if ok and v then return v end
    end
    return 0
end

local function opt(key, fallback)
    local addons = Viewpoint and Viewpoint.Addons
    if addons and addons.setting then
        local ok, v = pcall(addons.setting, ADDON, key)
        if ok and v ~= nil then
            return v
        end
    end
    return fallback
end

local function syncToJava()
    local b = ArcB580Bridge
    if not b then return end
    if opt("enabled", nil) == nil then return end

    local addons = Viewpoint and Viewpoint.Addons
    if not loggedSource and addons and addons.setting then
        local ok, v = pcall(addons.setting, ADDON, "enabled")
        if ok and v ~= nil then
            loggedSource = true
            print("[Viewpoint ArcB580] Linked to Viewpoint Addon settings page (" .. ADDON .. ")")
        end
    end

    pcall(b.setGeneral,
        opt("enabled", true) == true,
        opt("intelOnly", true) == true,
        opt("suppressWarning", false) == true,
        opt("corpseNpeFix", true) == true)

    pcall(b.setBarriers,
        opt("frameStreamSync", true) == true,
        tonumber(opt("ringSizeMiB", 256)) or 256,
        opt("shadowBarriers", true) == true,
        opt("carLampBarriers", true) == true,
        opt("skyCloudBarriers", true) == true,
        opt("worldBarriers", true) == true,
        opt("postBarriers", true) == true)

    if b.setComputeBarriers then
        pcall(b.setComputeBarriers, opt("computeBarriers", true) == true)
    end
    if b.setDisableFrameBetween then
        pcall(b.setDisableFrameBetween, opt("disableFrameBetween", true) == true)
    end

    pcall(b.setShaders,
        opt("epipolarFix", true) == true,
        opt("tessellationFix", true) == true,
        opt("modelSkinFix", true) == true)

    pcall(b.setDiagnostics,
        opt("debugLog", false) == true,
        tostring(opt("debugScope", "all") or "all"),
        tonumber(opt("debugIntervalSec", 15)) or 15,
        opt("dumpReport", false) == true)
end

local function onTick()
    local t = nowMs()
    if t > 0 and (t - lastPoll) < POLL_MS then return end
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
