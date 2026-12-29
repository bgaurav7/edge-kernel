import Darwin
import Foundation

/// Facts about the device, taken at the start of a run. Plain strings so they go straight into the report.
public enum Device {
    public static func snapshot() -> [String: String] {
        [
            "manufacturer": "Apple",
            "model": model,
            "machine_id": machineID,
            "os": osVersion,
            "chip": chip,
            "architecture": "arm64",
            "ram_mb": String(ProcessInfo.processInfo.physicalMemory / 1_048_576),
            "cores": String(ProcessInfo.processInfo.activeProcessorCount),
            "thermal": thermal(),
        ]
    }

    /// Thermal state by name: NOMINAL is cool, anything above means the device may be throttling.
    public static func thermal() -> String {
        switch ProcessInfo.processInfo.thermalState {
        case .nominal: "NOMINAL"
        case .fair: "FAIR"
        case .serious: "SERIOUS"
        case .critical: "CRITICAL"
        @unknown default: "UNKNOWN"
        }
    }

    /// Physical footprint of this app in MB: the number the system uses for memory pressure.
    public static func memoryMb() -> Double {
        var info = task_vm_info_data_t()
        var count = mach_msg_type_number_t(MemoryLayout<task_vm_info_data_t>.size / MemoryLayout<natural_t>.size)
        let kr = withUnsafeMutablePointer(to: &info) {
            $0.withMemoryRebound(to: integer_t.self, capacity: Int(count)) {
                task_info(mach_task_self_, task_flavor_t(TASK_VM_INFO), $0, &count)
            }
        }
        return kr == KERN_SUCCESS ? Double(info.phys_footprint) / 1_048_576 : 0
    }

    private static var isSimulator: Bool { ProcessInfo.processInfo.environment["SIMULATOR_DEVICE_NAME"] != nil }

    private static var model: String {
        isSimulator ? "Simulator (\(ProcessInfo.processInfo.environment["SIMULATOR_DEVICE_NAME"] ?? "unknown"))" : machineID
    }

    private static var machineID: String {
        var size = 0
        sysctlbyname("hw.machine", nil, &size, nil, 0)
        var buffer = [CChar](repeating: 0, count: size)
        sysctlbyname("hw.machine", &buffer, &size, nil, 0)
        return String(cString: buffer)
    }

    private static var osVersion: String {
        let v = ProcessInfo.processInfo.operatingSystemVersion
        return "iOS \(v.majorVersion).\(v.minorVersion).\(v.patchVersion)" + (isSimulator ? " (Simulator)" : "")
    }

    // shortcut: chip names for A13 to A18 and M1 to M4 only (values from XNU cpuid.h); newer chips show the machine id.
    private static var chip: String {
        var family: UInt32 = 0
        var size = MemoryLayout<UInt32>.size
        sysctlbyname("hw.cpufamily", &family, &size, nil, 0)
        let names: [UInt32: String] = [
            0x462504d2: "A13", 0x1b588bb3: "A14 / M1", 0xda33d83d: "A15 / M2",
            0x8765edea: "A16 / M3", 0xfa33415e: "A17 Pro / M4", 0x6f5129ac: "A18",
        ]
        return names[family] ?? machineID
    }
}
