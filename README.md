# Lagos traffic light simulator

A Java program that compares ordinary fixed-timer traffic lights with lights
that respond to the number of vehicles on the road. It simulates twelve
junctions named after places in Lagos, with cars, danfos, kekes, BRT buses,
trucks and emergency vehicles.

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
the system on each side, the traffic pattern and the speed, or send an extra
emergency vehicle.

## How each feature works

| Feature | How it works | Code |
| --- | --- | --- |
| Vehicle movement | Each vehicle accelerates, follows the one in front and brakes using the Intelligent Driver Model. Some danfos stop in the lane to pick up passengers. | `Simulation` |
| Dynamic lights | Each junction counts the vehicles waiting for each green phase and gives green to the one that needs it most. A road that is full ahead counts for less. | `AdaptiveController` |
| Congestion detection | Measures how much of each road's fullest lane is covered by slow vehicles. An alert is raised after 30 seconds at "Go-slow" or worse. | `CongestionMonitor` |
| Emergency priority | An approaching ambulance or fire engine gets green early enough for the queue ahead of it to clear. | `AdaptiveController` |
| Comparison | Runs every system on identical traffic, for 10 simulated hours in each of 4 traffic patterns. | `Comparison` |

Every change of green goes through 3 seconds of yellow and 2 seconds of all-red.
A phase with vehicles waiting is put next in line after 100 seconds of red.

## Results

Average delay per trip in seconds, and the change from the fixed timer:

| Traffic | Fixed timer | Adaptive + priority | Change | Emergency vehicles, fixed | Emergency vehicles, priority |
| --- | --- | --- | --- | --- | --- |
| Morning rush to the Island | 449 | 298 | -34% | 336 | 71 |
| Evening rush to the Mainland | 472 | 316 | -33% | 384 | 103 |
| Heavy rain, one road flooded | 352 | 189 | -46% | 290 | 48 |
| Off-peak | 126 | 66 | -47% | 128 | 6 |

The adaptive system had the lower delay in all 40 paired runs. It was not better
on everything: in both rush hours it raised about 27% more congestion alerts,
although its roads spent less total time congested.

The fixed timer uses one all-day plan, chosen by `tune` as the best of 36 sets of
green times, with a green wave tested on the best five. A city that changes its
plan by time of day would do better than this baseline, most of all off-peak.

## What this can and cannot tell you

The simulation shows that the method works in a model. It does not predict what
would happen on real Lagos roads:

- The map is a simplified grid that borrows real place names.
- Traffic volumes, vehicle mix and passenger numbers are assumptions, not counts.
- Drivers obey the lights, keep their lane and do not block junctions.
- Pedestrians, okadas, hawkers, potholes, power cuts and breakdowns are left out.
- Vehicles do not pull over for a siren; emergency vehicles gain only from the lights.

To make it useful for a real junction, replace the flows in `Scenario` with
measured counts and the grid in `RoadNetwork` with the real layout. Real
installations would also need vehicle detectors and backup power.
