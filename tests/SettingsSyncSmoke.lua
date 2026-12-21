-- The optional client script only synchronizes settings. Multiplayer can unload it entirely.
local clock, calls = 1000, 0
local function event()
    local event = {}
    event.Add = function(fn) event.run = fn end
    return event
end
Events = { OnMainMenuEnter = event(), OnFETick = event(), OnTickEvenPaused = event() }
function getTimestampMs() return clock end
local options = {
    enabled = true,
    intelOnly = false,
    suppressWarning = false,
    corpseNpeFix = true,
    frameStreamSync = true,
    alchemistIndirectMode = "dedicated_bo",
    alchemistVehicleShader = "early_z",
    ringSizeMiB = 128,
    shadowBarriers = true,
    carLampBarriers = true,
    skyCloudBarriers = true,
    worldBarriers = true,
    postBarriers = true,
    computeBarriers = true,
    disableFrameBetween = true,
    epipolarFix = true,
    tessellationFix = true,
    modelSkinFix = true,
    debugLog = true,
    debugScope = "shaders",
    debugIntervalSec = 20,
}
local enabledReads, failSecondEnabled, throwOnKey = 0, false, nil
Viewpoint = { Addons = { setting = function(id, key)
    assert(id == "intel-arc-fix")
    if key == "enabled" then
        enabledReads = enabledReads + 1
        if failSecondEnabled and enabledReads > 1 then
            return nil
        end
    end
    if throwOnKey == key then
        error("simulated transient settings read failure: " .. key)
    end
    return options[key]
end } }
local enabled, intelOnly, ringSize, logging, scope, interval, dumpFlag, indirect, vehicle
local generalCalls, barrierCalls, computeCalls, frameBetweenCalls, shaderCalls = 0, 0, 0, 0, 0
ArcB580Bridge = {
    setGeneral = function(value, intel) generalCalls, enabled, intelOnly = generalCalls + 1, value, intel end,
    setDiagnostics = function(log, s, sec, dump) calls, logging, scope, interval, dumpFlag = calls + 1, log, s, sec, dump end,
    setBarriers = function(sync, ring) barrierCalls, ringSize = barrierCalls + 1, ring end,
    setAlchemistIndirectMode = function(mode) indirect = mode end,
    setAlchemistVehicleShader = function(mode) vehicle = mode end,
    setComputeBarriers = function() computeCalls = computeCalls + 1 end,
    setDisableFrameBetween = function() frameBetweenCalls = frameBetweenCalls + 1 end,
    setShaders = function() shaderCalls = shaderCalls + 1 end
}
dofile("mod/42.23/media/lua/client/ViewpointArcB580_Options.lua")
Events.OnFETick.run()
assert(calls == 1 and generalCalls == 1 and barrierCalls == 1 and computeCalls == 1 and frameBetweenCalls == 1 and shaderCalls == 1)
assert(enabled == true and intelOnly == false and ringSize == 128 and logging == true and scope == "shaders" and interval == 20 and dumpFlag == false)
assert(enabledReads == 1)
assert(indirect == "dedicated_bo" and vehicle == "early_z")

-- Re-using validated enabled=false must not re-read and default to true.
options.enabled = false
options.alchemistIndirectMode = "stock"
options.alchemistVehicleShader = "off"
enabledReads = 0
failSecondEnabled = true
clock = 1499
Events.OnTickEvenPaused.run()
assert(calls == 1 and indirect == "dedicated_bo" and vehicle == "early_z")
clock = 1500
Events.OnTickEvenPaused.run()
assert(calls == 2 and enabled == false and enabledReads == 1 and indirect == "stock" and vehicle == "off")
failSecondEnabled = false

-- Transient nil reads retain previously synced settings instead of resetting to defaults.
options.intelOnly = nil
options.ringSizeMiB = nil
options.alchemistIndirectMode = nil
options.alchemistVehicleShader = nil
vehicle = "full"
indirect = "direct" -- A missing Lua value must not overwrite a newer Java poll.
options.debugLog = nil
options.debugScope = nil
options.debugIntervalSec = nil
clock = 2000
Events.OnTickEvenPaused.run()
assert(calls == 3 and enabled == false and intelOnly == false and ringSize == 128 and logging == true and scope == "shaders" and interval == 20)
assert(indirect == "direct" and vehicle == "full")

-- Thrown read error aborts the sync without clobbering retained settings.
options.enabled = true
options.alchemistIndirectMode = "stock"
throwOnKey = "debugLog"
clock = 2500
Events.OnTickEvenPaused.run()
assert(calls == 3 and enabled == false and intelOnly == false and ringSize == 128 and logging == true and scope == "shaders" and interval == 20)
throwOnKey = nil
assert(indirect == "direct")

ArcB580Bridge = nil
Events.OnMainMenuEnter.run()
assert(calls == 3)

-- Lua reset with partial initial reads must NOT push defaults over existing Java values.
local savedBridge = {
    setAlchemistIndirectMode = function(mode) indirect = mode end,
    setGeneral = function(value, intel) generalCalls, enabled, intelOnly = generalCalls + 1, value, intel end,
    setDiagnostics = function(log, s, sec, dump) calls, logging, scope, interval, dumpFlag = calls + 1, log, s, sec, dump end,
    setBarriers = function(sync, ring) barrierCalls, ringSize = barrierCalls + 1, ring end,
    setComputeBarriers = function() computeCalls = computeCalls + 1 end,
    setDisableFrameBetween = function() frameBetweenCalls = frameBetweenCalls + 1 end,
    setShaders = function() shaderCalls = shaderCalls + 1 end
}
ArcB580Bridge = savedBridge
enabled, intelOnly, ringSize, logging, scope, interval = true, false, 128, true, "shaders", 20
generalCalls, barrierCalls, computeCalls, frameBetweenCalls, shaderCalls, calls = 0, 0, 0, 0, 0, 0
Events = { OnMainMenuEnter = event(), OnFETick = event(), OnTickEvenPaused = event() }
options = {
    enabled = true,
    intelOnly = nil,
    suppressWarning = false,
    corpseNpeFix = true,
    frameStreamSync = true,
    ringSizeMiB = nil,
    shadowBarriers = true,
    carLampBarriers = true,
    skyCloudBarriers = true,
    worldBarriers = true,
    postBarriers = true,
    computeBarriers = nil,
    disableFrameBetween = nil,
    epipolarFix = true,
    tessellationFix = nil,
    modelSkinFix = true,
    debugLog = true,
    debugScope = "shaders",
    debugIntervalSec = nil,
}
dofile("mod/42.23/media/lua/client/ViewpointArcB580_Options.lua")
clock = 3000
Events.OnFETick.run()
assert(generalCalls == 0 and barrierCalls == 0 and computeCalls == 0 and frameBetweenCalls == 0 and shaderCalls == 0 and calls == 0)
assert(indirect == "direct")
assert(intelOnly == false and ringSize == 128 and logging == true and scope == "shaders" and interval == 20)

-- Once complete values for each group are read, deferred groups apply with real values.
options.intelOnly = false
options.ringSizeMiB = 128
options.alchemistIndirectMode = "dedicated_bo"
options.computeBarriers = false
options.disableFrameBetween = false
options.tessellationFix = false
options.debugIntervalSec = 25
clock = 3500
Events.OnTickEvenPaused.run()
assert(generalCalls == 1 and barrierCalls == 1 and computeCalls == 1 and frameBetweenCalls == 1 and shaderCalls == 1 and calls == 1)
assert(enabled == true and intelOnly == false and ringSize == 128 and logging == true and scope == "shaders" and interval == 25 and dumpFlag == false)
assert(indirect == "dedicated_bo")
savedBridge.setAlchemistIndirectMode = nil
Events.OnMainMenuEnter.run()
assert(calls == 2)

local log, linked, attempts = print, 0, 0
print = function(line) if string.find(line, "Linked", 1, true) then linked = linked + 1 end end
getTimestampMs = nil
savedBridge.setGeneral = function() attempts = attempts + 1; error("setter failure") end
enabledReads = 0
dofile("mod/42.23/media/lua/client/ViewpointArcB580_Options.lua")
for i = 1, 300 do Events.OnTickEvenPaused.run() end
assert(linked == 0 and attempts > 0 and attempts <= 11 and enabledReads == attempts,
    "false Linked=" .. linked .. ", attempts=" .. attempts .. ", reads=" .. enabledReads)
savedBridge.setGeneral = function() end
for i = 1, 60 do Events.OnFETick.run() end
assert(linked == 1)
print = log
print("PASS: settings sync, single enabled read, failed-read retention, Lua reset, throwing setter, missing clock: false Linked=0, polls=" .. attempts .. "/300, recovery")
