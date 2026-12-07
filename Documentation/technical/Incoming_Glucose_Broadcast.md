
# Integration with xDrip via Broadcast Intent

## Overview
This documentation provides guidance on how to send a broadcast intent from a third-party Android application to insert a glucose sensor record into the xDrip application. There are a few different broadcast receivers but this documents the Nightscout Emulation receiver just for glucose records.

## Sending a Broadcast Intent
To insert a glucose sensor record into xDrip, construct and send a broadcast intent with specific parameters as described below.

### Intent Action
Use the following intent action when constructing the intent:
```java
Intent intent = new Intent("com.eveningoutpost.dexdrip.NS_EMULATOR");
```

### Intent Package
Always address the broadcast to xDrip explicitly:
```java
intent.setPackage("com.eveningoutpost.dexdrip");
```
This is required. Manifest-declared receivers stopped receiving implicit broadcasts in Android 8. An implicit broadcast will appear to work, because xDrip also registers this receiver at runtime, but it stops being delivered whenever the xDrip process is not running, with no error on either side.

You only need a `<queries>` entry for xDrip if your app also checks whether xDrip is installed, for example with `queryBroadcastReceivers` or `getPackageInfo`. Delivery works without it.

### Extra Parameters
Add extra parameters to the intent for the data collection and JSON payload containing the sensor readings.

- Collection: Indicate the type of data collection using the key `"collection"` with the value `"entries"`.
- Data: Provide the glucose sensor readings in a JSON array format with the key `"data"`.

### JSON Payload Structure
Construct the JSON payload with the glucose sensor readings as follows:
- Each reading should be a JSON object with the following attributes:
    - `"type"`: Set to `"sgv"` for sensor glucose value record.
    - `"date"`: The timestamp of the reading in milliseconds since epoch.
    - `"sgv"`: The glucose value in mg/dL.
    - `"direction"`: The rate of change of the glucose value, represented by a string such as `"SingleUp"`. Refer to `BgReading.slopefromName()` for possible values.

Send exactly one reading per broadcast. An array with more than one element is treated as a Libre OOP result, not as glucose readings, and nothing is inserted. A reading within about 4 minutes of one xDrip already has is dropped as a duplicate, so sending the same reading again is safe.

Here is an example JSON payload with a single reading:
```java
final JSONArray sgv_array = new JSONArray();
final JSONObject sgv_object = new JSONObject();
sgv_object.put("type", "sgv");
sgv_object.put("date", 1526817691000.0);
sgv_object.put("sgv", 158);
sgv_object.put("direction", "SingleUp");
sgv_array.put(sgv_object);
intent.putExtra("data", sgv_array.toString());
```

A code example of this is in the unit test source tree in `NSEmulatorReceiverTest.bgReadingExampleBroadcast()`

### Sending the Intent
After constructing the intent, use `sendBroadcast()` to send it:
```java
context.sendBroadcast(intent);
```

## Enabling the Integration
xDrip ignores these broadcasts unless `Hardware Data Source` is set to `Inter-app broadcast` (or xDrip is an `xDrip+ Sync Follower`). Otherwise the reading is dropped with no error on either side. Releases made before that option was renamed list it as `640G / EverSense`.
