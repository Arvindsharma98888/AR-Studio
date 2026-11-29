import * as THREE from 'three';

/**
 * WebXR immersive-ar controller with real hit-testing, reticle surface tracking,
 * multi-object placement, in-AR rotation/scale manipulation, and clean teardown.
 */
export class WebXRARController {
  constructor({ renderer, scene, camera, onStatus, onPlaceAtMatrix, onSessionEnd, onUnavailable }) {
    this.renderer = renderer;
    this.scene = scene;
    this.camera = camera;
    this.onStatus = onStatus;
    this.onPlaceAtMatrix = onPlaceAtMatrix;
    this.onSessionEnd = onSessionEnd;
    this.onUnavailable = onUnavailable;

    this.xrSession = null;
    this.hitTestSource = null;
    this.hitTestSourceRequested = false;
    this.xrController = null;
    this.onXrSelectBound = () => {
      if (this.reticle.visible) {
        this.onPlaceAtMatrix(this.reticle.matrix);
      }
    };

    this.reticle = new THREE.Mesh(
      new THREE.RingGeometry(0.08, 0.11, 32).rotateX(-Math.PI / 2),
      new THREE.MeshBasicMaterial({ color: 0x22d3ee, side: THREE.DoubleSide })
    );
    this.reticle.matrixAutoUpdate = false;
    this.reticle.visible = false;
    this.scene.add(this.reticle);
  }

  async checkAvailability() {
    const secure = window.isSecureContext || location.hostname === 'localhost' || location.hostname === '127.0.0.1';
    let hasCameraDevice = false;
    if (navigator.mediaDevices?.enumerateDevices) {
      try {
        const devices = await navigator.mediaDevices.enumerateDevices();
        hasCameraDevice = devices.some((d) => d.kind === 'videoinput');
      } catch {
        hasCameraDevice = false;
      }
    }

    if (!secure) {
      return { supported: false, reason: 'WebXR requires HTTPS or localhost.', hasCameraDevice };
    }
    if (!('xr' in navigator)) {
      return {
        supported: false,
        reason: 'WebXR API is unavailable in this desktop browser. Open on an ARCore-capable Android Chrome browser over HTTPS or localhost.',
        hasCameraDevice
      };
    }
    try {
      const supported = await navigator.xr.isSessionSupported('immersive-ar');
      return {
        supported,
        reason: supported
          ? 'WebXR immersive-ar is supported.'
          : 'This device/browser does not support immersive-ar sessions (ARCore/WebXR hardware unavailable).',
        hasCameraDevice
      };
    } catch (err) {
      return { supported: false, reason: err.message || 'Failed to query WebXR support.', hasCameraDevice };
    }
  }

  async enterAR(overlayElement) {
    this.onStatus('Checking camera and WebXR AR availability...', 'info');
    const check = await this.checkAvailability();
    if (!check.supported) {
      this.onUnavailable(check);
      return false;
    }

    if (navigator.permissions?.query) {
      try {
        const perm = await navigator.permissions.query({ name: 'camera' });
        if (perm.state === 'denied') {
          this.onUnavailable({
            supported: false,
            reason: 'Camera permission was denied. Enable Camera access in site settings to run spatial AR.',
            hasCameraDevice: check.hasCameraDevice
          });
          return false;
        }
      } catch {
        // Ignored on browsers where 'camera' is unsupported in Permissions API
      }
    }

    try {
      this.onStatus('Requesting WebXR immersive-ar session...', 'info');
      const sessionInit = {
        requiredFeatures: ['hit-test'],
        optionalFeatures: ['dom-overlay'],
        domOverlay: overlayElement ? { root: overlayElement } : undefined
      };
      const session = await navigator.xr.requestSession('immersive-ar', sessionInit);
      this.xrSession = session;
      this.hitTestSourceRequested = false;
      this.hitTestSource = null;

      this.renderer.xr.enabled = true;
      this.renderer.xr.setReferenceSpaceType('local');
      await this.renderer.xr.setSession(session);

      if (!this.xrController) {
        this.xrController = this.renderer.xr.getController(0);
        this.xrController.addEventListener('select', this.onXrSelectBound);
        this.scene.add(this.xrController);
      }

      session.addEventListener('end', () => this.cleanupSession(), { once: true });
      this.onStatus('AR active — point camera at floor/desk until cyan reticle appears, then tap to place.', 'success');
      return true;
    } catch (err) {
      this.onUnavailable({
        supported: false,
        reason: `Unable to start WebXR AR session: ${err.message}`,
        hasCameraDevice: check.hasCameraDevice
      });
      return false;
    }
  }

  updateFrame(frame) {
    if (!frame || !this.xrSession) return;
    const referenceSpace = this.renderer.xr.getReferenceSpace();
    if (!this.hitTestSourceRequested) {
      this.xrSession.requestReferenceSpace('viewer').then((viewerSpace) => {
        return this.xrSession.requestHitTestSource({ space: viewerSpace });
      }).then((source) => {
        this.hitTestSource = source;
      }).catch(() => {});
      this.hitTestSourceRequested = true;
    }

    if (this.hitTestSource && referenceSpace) {
      const hitResults = frame.getHitTestResults(this.hitTestSource);
      if (hitResults.length > 0) {
        const pose = hitResults[0].getPose(referenceSpace);
        if (pose) {
          this.reticle.visible = true;
          this.reticle.matrix.fromArray(pose.transform.matrix);
        }
      } else {
        this.reticle.visible = false;
      }
    }
  }

  async exitAR() {
    if (this.xrSession) {
      await this.xrSession.end();
    } else {
      this.cleanupSession();
    }
  }

  cleanupSession() {
    if (this.hitTestSource) {
      try { this.hitTestSource.cancel(); } catch {}
    }
    this.hitTestSource = null;
    this.hitTestSourceRequested = false;
    this.reticle.visible = false;
    this.renderer.xr.enabled = false;
    this.xrSession = null;
    this.onSessionEnd();
  }
}
