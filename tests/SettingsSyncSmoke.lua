-- The optional client script only synchronizes settings. Multiplayer can unload it entirely.
local clock, calls = 1000, 0
local function event()
    local event = {}
    event.Add = function(fn) event.run = fn end
    return event
end
Events = { OnMainMenuEnter = event(), OnFETick = event(), OnTickEvenPaused = event() }
function getTimestampMs() return clock end
local options = { enabled = true, intelOnly = false, ringSizeMiB = 128, debugLog = true, debugScope = "shaders", debugIntervalSec = 20 }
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
local enabled, intelOnly, ringSize, logging, scope, interval
ArcB580Bridge = {
    setGeneral = function(value, intel) enabled, intelOnly = value, intel end,
    setDiagnostics = function(log, s, sec) calls, logging, scope, interval = calls + 1, log, s, sec end,
    setBarriers = function(sync, ring) ringSize = ring end,
    setShaders = function() end
}
dofile("mod/42.23/media/lua/client/ViewpointArcB580_Options.lua")
Events.OnFETick.run()
assert(calls == 1 and enabled == true and intelOnly == false and ringSize == 128 and logging == true and scope == "shaders" and interval == 20)
assert(enabledReads == 1)

-- Re-using validated enabled=false must not re-read and default to true.
options.enabled = false
enabledReads = 0
failSecondEnabled = true
clock = 1499
Events.OnTickEvenPaused.run()
assert(calls == 1)
clock = 1500
Events.OnTickEvenPaused.run()
assert(calls == 2 and enabled == false and enabledReads == 1)
failSecondEnabled = false

-- Transient nil reads retain previously synced settings instead of resetting to defaults.
options.intelOnly = nil
options.ringSizeMiB = nil
options.debugLog = nil
options.debugScope = nil
options.debugIntervalSec = nil
clock = 2000
Events.OnTickEvenPaused.run()
assert(calls == 3 and enabled == false and intelOnly == false and ringSize == 128 and logging == true and scope == "shaders" and interval == 20)

-- Thrown read error aborts the sync without clobbering retained settings.
options.enabled = true
throwOnKey = "debugLog"
clock = 2500
Events.OnTickEvenPaused.run()
assert(calls == 3 and enabled == false and intelOnly == false and ringSize == 128 and logging == true and scope == "shaders" and interval == 20)
throwOnKey = nil

ArcB580Bridge = nil
Events.OnMainMenuEnter.run()
assert(calls == 3)
print("PASS: optional client settings sync, single enabled read, failed-read retention, throttle and unavailable bridge")
