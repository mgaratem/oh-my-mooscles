// Lee las mediciones de una Xiaomi Body Composition Scale S400 (MJTZC01YM) por Bluetooth.
// Formato de trama y vectores de prueba: https://github.com/Bluetooth-Devices/xiaomi-ble
import CommonCrypto
import CoreBluetooth
import Foundation

let idsS400: Set<Int> = [0x30D9, 0x3BD5, 0x48CF, 0x4FC2]

struct Config: Decodable {
    let mac: String
    let bindkey: String
}

struct Medicion: Equatable {
    var perfil: Int
    var pesoKg: Double?
    var pulso: Int?
    var impedanciaOhm: Double?
    var timestamp: UInt32
}

func bytes(hex: String) -> [UInt8]? {
    let limpio = Array(hex.filter { $0 != ":" && !$0.isWhitespace })
    guard limpio.count % 2 == 0 else { return nil }
    var salida: [UInt8] = []
    for i in stride(from: 0, to: limpio.count, by: 2) {
        guard let b = UInt8(String(limpio[i...i + 1]), radix: 16) else { return nil }
        salida.append(b)
    }
    return salida
}

func aes(_ bloque: [UInt8], clave: [UInt8]) -> [UInt8] {
    var salida = [UInt8](repeating: 0, count: 16)
    var n = 0
    let estado = CCCrypt(CCOperation(kCCEncrypt), CCAlgorithm(kCCAlgorithmAES), CCOptions(kCCOptionECBMode),
                         clave, clave.count, nil, bloque, 16, &salida, 16, &n)
    precondition(estado == kCCSuccess, "Error AES \(estado)")
    return salida
}

/// AES-128-CCM con nonce de 12 bytes y tag de 4. Devuelve nil si el tag no coincide.
func descifrarCCM(cifrado: [UInt8], tag: [UInt8], nonce: [UInt8], aad: [UInt8], clave: [UInt8]) -> [UInt8]? {
    func contador(_ i: Int) -> [UInt8] {
        aes([0x02] + nonce + [UInt8(i >> 16 & 0xFF), UInt8(i >> 8 & 0xFF), UInt8(i & 0xFF)], clave: clave)
    }
    let claro = cifrado.enumerated().map { i, b in b ^ contador(i / 16 + 1)[i % 16] }

    func rellenar(_ d: [UInt8]) -> [UInt8] { d + [UInt8](repeating: 0, count: (16 - d.count % 16) % 16) }
    let n = claro.count
    let datos = [0x4A] + nonce + [UInt8(n >> 16 & 0xFF), UInt8(n >> 8 & 0xFF), UInt8(n & 0xFF)]
        + rellenar([0, UInt8(aad.count)] + aad) + rellenar(claro)
    var mac = [UInt8](repeating: 0, count: 16)
    for i in stride(from: 0, to: datos.count, by: 16) {
        mac = aes(zip(mac, datos[i..<i + 16]).map { $0 ^ $1 }, clave: clave)
    }
    let esperado = zip(mac.prefix(4), contador(0)).map { $0 ^ $1 }
    return esperado == tag ? claro : nil
}

enum Trama: Equatable {
    case otroDispositivo
    case sinMedicion
    case claveIncorrecta
    case medicion(Medicion)
}

func interpretar(_ d: [UInt8], mac: [UInt8]?, clave: [UInt8]?) -> Trama {
    guard d.count >= 5, idsS400.contains(Int(d[2]) | Int(d[3]) << 8) else { return .otroDispositivo }
    let control = Int(d[0]) | Int(d[1]) << 8
    let cifrada = control & 0x08 != 0, conMac = control & 0x10 != 0
    let conCapacidad = control & 0x20 != 0, conObjeto = control & 0x40 != 0
    guard cifrada, conObjeto, let mac, let clave else { return .sinMedicion }

    var i = conMac ? 11 : 5
    if conCapacidad {
        guard d.count > i else { return .sinMedicion }
        i += d[i] & 0x20 != 0 ? 2 : 1
    }
    guard d.count >= i + 9 else { return .sinMedicion }

    let nonce = Array(mac.reversed()) + d[2..<5] + d[(d.count - 7)..<(d.count - 4)]
    guard let p = descifrarCCM(cifrado: Array(d[i..<(d.count - 7)]), tag: Array(d.suffix(4)),
                               nonce: nonce, aad: [0x11], clave: clave) else { return .claveIncorrecta }
    guard p.count == 12, p[0] == 0x16, p[1] == 0x6E, p[2] == 9 else { return .sinMedicion }

    func u32(_ o: Int) -> UInt32 { (0..<4).reduce(0) { $0 | UInt32(p[o + $1]) << (8 * UInt32($1)) } }
    let v = u32(4)
    let peso = Int(v & 0x7FF), pulso = Int(v >> 11 & 0x7F), impedancia = Int(v >> 18)
    if peso == 0 && pulso == 0 && impedancia == 0 { return .sinMedicion }
    return .medicion(Medicion(perfil: Int(p[3]),
                              pesoKg: peso > 0 ? Double(peso) / 10 : nil,
                              pulso: (1..<127).contains(pulso) ? pulso + 50 : nil,
                              impedanciaOhm: impedancia > 0 ? Double(impedancia) / 10 : nil,
                              timestamp: u32(8)))
}

// MARK: - Autotest

func autotest() -> Never {
    let macA = "8C:D0:B2:F6:BE:EF", claveA = "0728974d657a4b60964c1b1677f35f7c"
    let macB = "04:AE:47:67:C6:7C", claveB = "02d2900363ef629c736a4549677acbee"
    let t1 = "4859d53b0abc078ff2348c844138e930220000009e538599"
    typealias Caso = (nombre: String, trama: String, mac: String, clave: String, ok: (Trama) -> Bool)
    func med(_ t: Trama) -> Medicion? { if case .medicion(let m) = t { return m } else { return nil } }
    let casos: [Caso] = [
        ("peso, pulso e impedancia", t1, macA, claveA,
         { let m = med($0); return m?.pesoKg == 69.9 && m?.pulso == 92 && m?.impedanciaOhm == 543.2 && m?.perfil == 1 }),
        ("segunda impedancia", "4859d53b0bd6ef0b25db72785e7e2f46d6000000d8642df6", macA, claveA,
         { let m = med($0); return m != nil && m?.pesoKg == nil && m?.pulso == nil && m?.impedanciaOhm == 497.6 }),
        ("con calcetines", "4859d53b71530438b5894b242c209908da000000479ecda3", macB, claveB,
         { let m = med($0); return m?.pesoKg == 74.7 && m?.impedanciaOhm == nil }),
        ("pesa vacía", "4859d53b72036c6794355a19dbc864bfb3000000e4151dc8", macB, claveB, { $0 == .sinMedicion }),
        ("clave incorrecta", t1, macA, claveB, { $0 == .claveIncorrecta }),
    ]
    var fallas = 0
    for c in casos {
        let r = interpretar(bytes(hex: c.trama)!, mac: bytes(hex: c.mac), clave: bytes(hex: c.clave))
        let ok = c.ok(r)
        if !ok { fallas += 1 }
        print(ok ? "OK   " : "FALLA", c.nombre, ok ? "" : "-> \(r)")
    }
    exit(fallas == 0 ? 0 : 1)
}

// MARK: - Bluetooth

final class Lector: NSObject, CBCentralManagerDelegate {
    let mac: [UInt8]?, clave: [UInt8]?
    var central: CBCentralManager!
    var detectada = false
    var ultima: Trama?

    init(mac: [UInt8]?, clave: [UInt8]?) {
        self.mac = mac
        self.clave = clave
        super.init()
        central = CBCentralManager(delegate: self, queue: nil)
    }

    func centralManagerDidUpdateState(_ c: CBCentralManager) {
        switch c.state {
        case .poweredOn:
            print("Buscando la pesa. Súbete sin zapatos ni calcetines. Ctrl+C para salir.")
            c.scanForPeripherals(withServices: nil, options: [CBCentralManagerScanOptionAllowDuplicatesKey: true])
        case .poweredOff: print("El Bluetooth está apagado."); exit(1)
        case .unauthorized: print("Falta el permiso de Bluetooth: Ajustes > Privacidad y seguridad > Bluetooth."); exit(1)
        case .unsupported: print("Este equipo no permite Bluetooth LE."); exit(1)
        default: break
        }
    }

    func centralManager(_ c: CBCentralManager, didDiscover p: CBPeripheral,
                        advertisementData ad: [String: Any], rssi: NSNumber) {
        guard let servicios = ad[CBAdvertisementDataServiceDataKey] as? [CBUUID: Data],
              let datos = servicios[CBUUID(string: "FE95")] else { return }
        let trama = interpretar([UInt8](datos), mac: mac, clave: clave)
        if trama == .otroDispositivo { return }
        if !detectada {
            detectada = true
            print("S400 detectada (señal \(rssi) dBm).")
            if clave == nil { print("Falta config.json con la MAC y la clave para leer las mediciones.") }
        }
        if trama == ultima { return }
        ultima = trama
        switch trama {
        case .claveIncorrecta: print("No se pudo descifrar: revisa la MAC y la clave de config.json.")
        case .medicion(let m):
            var partes = ["perfil \(m.perfil)"]
            if let v = m.pesoKg { partes.append("peso \(v) kg") }
            if let v = m.pulso { partes.append("pulso \(v) lpm") }
            if let v = m.impedanciaOhm { partes.append("impedancia \(v) ohm") }
            print(partes.joined(separator: " | "))
        default: break
        }
    }
}

setvbuf(stdout, nil, _IOLBF, 0)
if CommandLine.arguments.contains("--autotest") { autotest() }

var mac: [UInt8]?, clave: [UInt8]?
let rutaConfig = URL(fileURLWithPath: #filePath).deletingLastPathComponent().appendingPathComponent("config.json")
if FileManager.default.fileExists(atPath: rutaConfig.path) {
    guard let datos = try? Data(contentsOf: rutaConfig),
          let config = try? JSONDecoder().decode(Config.self, from: datos),
          let m = bytes(hex: config.mac), m.count == 6,
          let k = bytes(hex: config.bindkey), k.count == 16 else {
        print("config.json no es válido: la MAC debe tener 12 caracteres hexadecimales y la clave 32.")
        exit(1)
    }
    mac = m
    clave = k
}
let lector = Lector(mac: mac, clave: clave)
RunLoop.main.run()
