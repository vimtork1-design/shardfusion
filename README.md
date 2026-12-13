# Shard Fusion Profits (Fabric, Minecraft 26.2)

## Build (Windows)
1. Install Java 25 (JDK), e.g. from https://adoptium.net - tick "Set JAVA_HOME".
2. Unzip, then double-click build.bat (first run downloads a lot, give it several minutes).
3. The mod is build/libs/shardfusion-1.0.0.jar.

Mac/Linux: `sh gradlew build`. Or push this folder to a GitHub repo and download the jar from the Actions tab.

## Install
Install Fabric Loader for 26.2, then put the jar and Fabric API in your mods folder.

## Use
`/shardfusion` or `/sfu`. Click a row to see every recipe for that shard.

## Notes
- Profit = sale price x output count x (1 - tax) - price of both input stacks.
- Prices are the best listed price; large purchases can cost more.
- Bonus output from attributes is not counted.
- Recipes: SkyShards by Campion (MIT), see assets/shardfusion/SKYSHARDS_LICENSE.txt.
