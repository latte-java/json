//
// Copyright (c) 2026 The Latte Project
// SPDX-License-Identifier: MIT
//

// Prints the hottest CPU die temperature in °C: the median of five readings, 200 ms apart, of the highest "tdie"
// sensor. run-benchmarks.sh uses it to cool the machine down between libraries. Apple Silicon exposes these sensors
// through IOHIDEventSystemClient, which needs no root but has no public header, so its functions are declared here.
// Exits 1 when the machine has no die sensor.

import Foundation
import IOKit.hid

@_silgen_name("IOHIDEventSystemClientCreate")
func IOHIDEventSystemClientCreate(_ allocator: CFAllocator?) -> Unmanaged<AnyObject>

@_silgen_name("IOHIDEventSystemClientSetMatching")
func IOHIDEventSystemClientSetMatching(_ client: AnyObject, _ matching: CFDictionary) -> Int32

@_silgen_name("IOHIDEventSystemClientCopyServices")
func IOHIDEventSystemClientCopyServices(_ client: AnyObject) -> Unmanaged<CFArray>?

@_silgen_name("IOHIDServiceClientCopyProperty")
func IOHIDServiceClientCopyProperty(_ service: AnyObject, _ key: CFString) -> Unmanaged<AnyObject>?

@_silgen_name("IOHIDServiceClientCopyEvent")
func IOHIDServiceClientCopyEvent(_ service: AnyObject, _ type: Int64, _ options: Int32, _ timestamp: Int64) -> Unmanaged<AnyObject>?

@_silgen_name("IOHIDEventGetFloatValue")
func IOHIDEventGetFloatValue(_ event: AnyObject, _ field: Int32) -> Double

let temperatureEventType: Int64 = 15

func hottestDie(_ services: [AnyObject]) -> Double? {
  var hottest: Double?
  for service in services {
    guard let name = IOHIDServiceClientCopyProperty(service, "Product" as CFString)?.takeRetainedValue() as? String,
          name.contains("tdie"),
          let event = IOHIDServiceClientCopyEvent(service, temperatureEventType, 0, 0)?.takeRetainedValue() else {
      continue
    }
    let celsius = IOHIDEventGetFloatValue(event, Int32(temperatureEventType << 16))
    hottest = max(hottest ?? celsius, celsius)
  }
  return hottest
}

let client = IOHIDEventSystemClientCreate(kCFAllocatorDefault).takeRetainedValue()
// Usage page 0xff00, usage 5 selects the vendor temperature sensors.
_ = IOHIDEventSystemClientSetMatching(client, ["PrimaryUsagePage": 0xff00, "PrimaryUsage": 5] as CFDictionary)
let services = (IOHIDEventSystemClientCopyServices(client)?.takeRetainedValue() as? [AnyObject]) ?? []

var readings: [Double] = []
for i in 0..<5 {
  if i > 0 {
    Thread.sleep(forTimeInterval: 0.2)
  }
  if let celsius = hottestDie(services) {
    readings.append(celsius)
  }
}
guard !readings.isEmpty else {
  exit(1)
}
print(String(format: "%.1f", readings.sorted()[readings.count / 2]))
