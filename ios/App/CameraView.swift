import AVFoundation
import Photos
import SwiftUI

/// The camera for the watch's live view: the watch sees the picture and presses the shutter.
@MainActor
final class RemoteCamera: NSObject, ObservableObject {
    enum State: Equatable { case off, starting, on, notAllowed, unavailable }

    @Published private(set) var state: State = .off
    @Published private(set) var lastPhoto: UIImage?
    @Published private(set) var flashes = 0
    /// Returns false while the last picture is still on its way to the watch.
    var canSendPreview: (() -> Bool)?
    var onPreview: ((Data) -> Void)?

    let session = AVCaptureSession()
    private let photos = AVCapturePhotoOutput()
    private let frames = AVCaptureVideoDataOutput()
    private let queue = DispatchQueue(label: "camera")
    private let previews = PreviewMaker()
    private var position: AVCaptureDevice.Position = .back

    func start() async {
        guard state == .off || state == .notAllowed else { return }
        state = .starting
        guard await AVCaptureDevice.requestAccess(for: .video) else {
            state = .notAllowed
            return
        }
        previews.send = { [weak self] jpeg in
            Task { @MainActor in
                guard let self, self.state == .on, self.canSendPreview?() == true else { return }
                self.onPreview?(jpeg)
            }
        }
        guard configure() else {
            state = .unavailable
            return
        }
        await run(true)
        state = .on
    }

    func stop() async {
        guard state != .off else { return }
        state = .off
        await run(false)
    }

    private func run(_ on: Bool) async {
        let session = session
        await withCheckedContinuation { continuation in
            // Blocks for a moment, so not on the main queue
            queue.async {
                if on { session.startRunning() } else { session.stopRunning() }
                continuation.resume()
            }
        }
    }

    func flip() {
        position = position == .back ? .front : .back
        _ = configure()
    }

    private func configure() -> Bool {
        session.beginConfiguration()
        defer { session.commitConfiguration() }
        session.sessionPreset = .photo
        session.inputs.forEach(session.removeInput)
        guard let device = AVCaptureDevice.default(.builtInWideAngleCamera, for: .video, position: position),
              let input = try? AVCaptureDeviceInput(device: device), session.canAddInput(input) else { return false }
        session.addInput(input)
        if session.outputs.isEmpty {
            frames.alwaysDiscardsLateVideoFrames = true
            frames.setSampleBufferDelegate(previews, queue: queue)
            guard session.canAddOutput(photos), session.canAddOutput(frames) else { return false }
            session.addOutput(photos)
            session.addOutput(frames)
        }
        for output in [photos, frames] as [AVCaptureOutput] {
            guard let connection = output.connection(with: .video) else { continue }
            if connection.isVideoRotationAngleSupported(90) { connection.videoRotationAngle = 90 }
            if connection.isVideoMirroringSupported {
                connection.automaticallyAdjustsVideoMirroring = false
                connection.isVideoMirrored = position == .front
            }
        }
        return true
    }

    func takePhoto() {
        guard state == .on else { return }
        photos.capturePhoto(with: AVCapturePhotoSettings(), delegate: self)
    }
}

extension RemoteCamera: AVCapturePhotoCaptureDelegate {
    nonisolated func photoOutput(
        _ output: AVCapturePhotoOutput, willCapturePhotoFor resolvedSettings: AVCaptureResolvedPhotoSettings
    ) {
        Task { @MainActor in self.flashes += 1 }
    }

    nonisolated func photoOutput(
        _ output: AVCapturePhotoOutput, didFinishProcessingPhoto photo: AVCapturePhoto, error: Error?
    ) {
        guard let data = photo.fileDataRepresentation() else { return }
        PHPhotoLibrary.requestAuthorization(for: .addOnly) { status in
            guard status == .authorized else { return }
            PHPhotoLibrary.shared().performChanges {
                PHAssetCreationRequest.forAsset().addResource(with: .photo, data: data, options: nil)
            }
        }
        let small = UIImage(data: data)?.preparingThumbnail(of: CGSize(width: 180, height: 240))
        Task { @MainActor in self.lastPhoto = small }
    }
}

/// Makes the small pictures for the watch, on the camera's queue.
private final class PreviewMaker: NSObject, AVCaptureVideoDataOutputSampleBufferDelegate {
    var send: ((Data) -> Void)?
    private let context = CIContext()
    private var last = Date.distantPast
    private static let side = 216.0

    func captureOutput(_ output: AVCaptureOutput, didOutput buffer: CMSampleBuffer, from connection: AVCaptureConnection) {
        // Bluetooth carries a few of these per second
        guard -last.timeIntervalSinceNow > 0.12, let pixels = CMSampleBufferGetImageBuffer(buffer) else { return }
        last = .now
        let image = CIImage(cvPixelBuffer: pixels)
        let side = min(image.extent.width, image.extent.height)
        let square = image.cropped(to: CGRect(
            x: image.extent.midX - side / 2, y: image.extent.midY - side / 2, width: side, height: side
        ))
        let scaled = square.transformed(by: CGAffineTransform(scaleX: Self.side / side, y: Self.side / side))
        let quality = kCGImageDestinationLossyCompressionQuality as CIImageRepresentationOption
        guard let jpeg = context.jpegRepresentation(
            of: scaled, colorSpace: CGColorSpaceCreateDeviceRGB(), options: [quality: 0.35]
        ) else { return }
        send?(jpeg)
    }
}

/// The camera on the iPhone's own screen.
struct RemoteCameraView: View {
    @ObservedObject var camera: RemoteCamera
    let close: () -> Void
    @State private var isFlashing = false

    var body: some View {
        ZStack {
            Color.black.ignoresSafeArea()
            switch camera.state {
            case .notAllowed:
                ContentUnavailableView {
                    Label("Camera Not Allowed", systemImage: "camera.fill")
                } description: {
                    Text("Allow the camera for Galaxios in Settings.")
                } actions: {
                    Link("Open Settings", destination: URL(string: UIApplication.openSettingsURLString)!)
                }
            case .unavailable:
                ContentUnavailableView("No Camera", systemImage: "camera.fill")
            default:
                CameraPreview(session: camera.session).ignoresSafeArea()
            }
            Color.white.opacity(isFlashing ? 0.8 : 0).ignoresSafeArea()
            VStack {
                Text("Use your watch to take a photo")
                    .font(.subheadline.weight(.medium))
                    .padding(.horizontal, 14)
                    .padding(.vertical, 8)
                    .background(.ultraThinMaterial, in: Capsule())
                Spacer()
                controls
            }
            .padding(.vertical)
        }
        .environment(\.colorScheme, .dark)
        .onChange(of: camera.flashes) {
            isFlashing = true
            withAnimation(.easeOut(duration: 0.4)) { isFlashing = false }
        }
        .task { await camera.start() }
        .onDisappear { Task { await camera.stop() } }
    }

    private var controls: some View {
        HStack {
            Group {
                if let photo = camera.lastPhoto {
                    Image(uiImage: photo).resizable().scaledToFill()
                        .frame(width: 52, height: 52)
                        .clipShape(RoundedRectangle(cornerRadius: 10, style: .continuous))
                } else {
                    Button("Done", action: close).font(.headline)
                }
            }
            .frame(width: 72)
            Spacer()
            Button { camera.takePhoto() } label: {
                Circle().fill(.white).frame(width: 62, height: 62).padding(5)
                    .overlay(Circle().stroke(.white, lineWidth: 4))
            }
            .accessibilityLabel("Take Photo")
            Spacer()
            HStack(spacing: 18) {
                Button { camera.flip() } label: { Image(systemName: "arrow.triangle.2.circlepath.camera").font(.title2) }
                    .accessibilityLabel("Switch Camera")
                if camera.lastPhoto != nil {
                    Button(action: close) { Image(systemName: "xmark").font(.title2) }.accessibilityLabel("Close")
                }
            }
            .frame(width: 72)
        }
        .foregroundStyle(.white)
        .padding(.horizontal, 24)
    }
}

private struct CameraPreview: UIViewRepresentable {
    final class Layer: UIView {
        override static var layerClass: AnyClass { AVCaptureVideoPreviewLayer.self }
    }

    let session: AVCaptureSession

    func makeUIView(context: Context) -> Layer {
        let view = Layer()
        let layer = view.layer as? AVCaptureVideoPreviewLayer
        layer?.session = session
        layer?.videoGravity = .resizeAspect
        return view
    }

    func updateUIView(_ view: Layer, context: Context) {}
}
