-- The optional client script only synchronizes settings. Multiplayer can unload it entirely.
local clock, calls = 1000, 0
local function event()
    local event = {}
    event.Add = function(fn) event.run = fn end
    return event
end
Events = { OnMainMenuEnter = event(), OnFETick = event(), OnTickEvenPaused = event() }
function getTimestampMs() return clock end
local options = { enabled = true, debugLog = true, debugIntervalSec = 20 }
Viewpoint = { Addons = { setting = function(id, key)
    assert(id == "intel-arc-fix")
    return options[key]
end } }
local enabled, logging, interval
ArcB580Bridge = {
    setGeneral = function(value) enabled = value end,
    setDiagnostics = function(log, scope, sec) calls, logging, interval = calls + 1, log, sec end,
    setBarriers = function() end,
    setShaders = function() end
}
dofile("mod/42.23/media/lua/client/ViewpointArcB580_Options.lua")
Events.OnFETick.run()
assert(calls == 1 and enabled and logging and interval == 20)
options.enabled = false
clock = 1499
Events.OnTickEvenPaused.run()
assert(calls == 1)
clock = 1500
Events.OnTickEvenPaused.run()
assert(calls == 2 and enabled == false)
ArcB580Bridge = nil
Events.OnMainMenuEnter.run()
assert(calls == 2)
print("PASS: optional client settings sync, throttle and unavailable bridge")
