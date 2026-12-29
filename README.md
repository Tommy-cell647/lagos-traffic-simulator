# Lagos traffic light simulator

A Java program that compares ordinary fixed-timer traffic lights with lights
that respond to the number of vehicles on the road. It simulates twelve
junctions named after places in Lagos, joined by streets, main roads, an
expressway, flyovers and a lagoon bridge. Cars, danfos, kekes, BRT buses, trucks
and emergency vehicles each have their own icon.

It needs JDK 21 or later and no other libraries.

## Run it

From this folder, compile once:

```powershell
javac -d out src/lagostraffic/*.java test/lagostraffic/*.java
```

Then run any of these:

| Command | What it does |
| --- | --- |
| `java -cp out lagostraffic.Main` | Opens the live window |
| `java -cp out lagostraffic.Main compare` | Prints the full comparison and saves `results.csv` (about 30 seconds) |
| `java -cp out lagostraffic.Main tune` | Searches for the best fixed-timer plan (about a minute) |
| `java -cp out lagostraffic.SimulationTests` | Runs the tests |

The window shows two control systems handling the same traffic. You can change
the system on each side, the traffic pattern and the speed, or send an ambulance.
Use the mouse wheel to zoom, drag to move, or click the small map to jump to a
place. "Whole map" shows all twelve junctions at once.

## The roads

| Road | Lanes each way | Limit | Notes |
| --- | --- | --- | --- |
| Expressway | 3 | 80 km/h | Ogudu to Oyingbo, with a central barrier |
| Main road | 3 | 50 km/h | Danfos stop here for passengers |
| Local street | 2 | 40 km/h | Danfos stop here too |
| Flyover | 2 | 70 km/h | Ikorodu Road, over Palmgrove and Yaba; and Ojuelegba |
| Lagoon bridge | 3 | 80 km/h | Longer, but has no traffic lights |

Each driver picks the route they think is quickest, and drivers judge roads
differently, so the same journey is made in several ways. Danfos mostly avoid the
flyovers and bridge, and kekes also avoid the expressway. A driver who is stuck
behind a full road for 90 seconds goes another way.

## How each feature works

| Feature | How it works | Code |
| --- | --- | --- |
| Vehicle movement | Each vehicle accelerates, follows the one in front and brakes using the Intelligent Driver Model. Some danfos stop in the lane to pick up passengers. | `Simulation` |
| Dynamic lights | Each junction counts the vehicles waiting for each green phase and gives green to the one that needs it most. A road that is full ahead counts for less. | `AdaptiveController` |
| Congestion detection | Measures how much of each road's fullest lane is covered by slow vehicles. An alert is raised after 30 seconds at "Go-slow" or worse. | `CongestionMonitor` |
| Emergency priority | An approaching ambulance or fire engine gets green early enough for the queue ahead of it to clear. If it is still stuck after 45 seconds, the junction goes back to normal for a minute. | `AdaptiveController` |
| Routes, flyovers and bridge | Drivers choose routes with Dijkstra's algorithm. Traffic from a flyover merges with the road below one vehicle at a time. | `RouteFinder`, `RoadNetwork` |
| Icons and traffic lights | Drawn in code, with no image files. Each approach has one signal for ahead and right, and one for left. | `VehicleIcon`, `NetworkPanel` |
| Comparison | Runs every system on identical traffic, for 10 simulated hours in each of 4 traffic patterns. | `Comparison` |

Every change of green goes through 3 seconds of yellow and 2 seconds of all-red.
A phase with vehicles waiting is put next in line after 100 seconds of red.

## Results

Average delay per trip in seconds, and the change from the fixed timer:

| Traffic | Fixed timer | Adaptive + priority | Change | Emergency vehicles, fixed | Emergency vehicles, priority |
| --- | --- | --- | --- | --- | --- |
| Morning rush to the Island | 519 | 447 | -14% | 425 | 247 |
| Evening rush to the Mainland | 515 | 411 | -20% | 365 | 172 |
| Heavy rain, one road flooded | 362 | 215 | -41% | 310 | 70 |
| Off-peak | 133 | 65 | -51% | 123 | 14 |

The adaptive system had the lower delay in all 40 paired runs, but its advantage
is smallest when the roads are fullest: smarter lights cannot add road space. In
the rush hours roads were congested for slightly longer than with fixed timers,
and the number of trips completed rose by only 2% to 6%.

The fixed timer uses one all-day plan, the best that `tune` found by trying 27
sets of green times and then a green wave on the best five. A city that changes
its plan by time of day would do better than this baseline, most of all off-peak.

## What this can and cannot tell you

The simulation shows that the method works in a model. It does not predict what
would happen on real Lagos roads:

- The map is a sketch that borrows real place names. Its roads, flyovers and bridge
  are not the real layouts.
- Traffic volumes, vehicle mix and passenger numbers are assumptions, not counts.
- Drivers obey the lights, keep their lane and do not block junctions.
- Pedestrians, okadas, hawkers, potholes, power cuts and breakdowns are left out.
- Vehicles do not pull over for a siren; emergency vehicles gain only from the lights.

To make it useful for a real junction, replace the flows in `Scenario` with
measured counts and the map in `RoadNetwork` with the real layout. Real
installations would also need vehicle detectors and backup power.
