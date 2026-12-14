import { common } from '@kit.AbilityKit';
import { webview } from '@kit.ArkWeb';
import { util } from '@kit.ArkTS';
import { picker } from '@kit.CoreFileKit';
import { photoAccessHelper } from '@kit.MediaLibraryKit';

// loadData uses this as the IndexedDB origin. The actual HTML comes from rawfile.
const GALLERY_ORIGIN = 'https://mozang.invalid/';
const BATCH_LIMIT = 100;
const ALBUM_LIMIT = 500;
const ALBUM_MIME = 'application/x-mozang-album';

@Entry
@Component
struct Index {
  private controller: webview.WebviewController = new webview.WebviewController();

  private loadGallery(): void {
    try {
      const context = this.getUIContext().getHostContext() as common.UIAbilityContext;
      const bytes = context.resourceManager.getRawFileContentSync('index.html');
      const html = new util.TextDecoder().decodeWithStream(bytes)
        .replace('data-platform="web"', 'data-platform="harmony"');
      this.controller.loadData(html, 'text/html', 'UTF-8', GALLERY_ORIGIN, GALLERY_ORIGIN);
    } catch {
      this.getUIContext().getPromptAction().showToast({ message: '无法加载画廊，请检查安装包。' });
    }
  }

  private async chooseFiles(accept: string[], result: FileSelectorResult): Promise<void> {
    let uris: string[] = [];
    try {
      const albumBatch = accept.includes(ALBUM_MIME);
      if (albumBatch || accept.includes('image/*')) {
        const options = new photoAccessHelper.PhotoSelectOptions();
        options.MIMEType = photoAccessHelper.PhotoViewMIMETypes.IMAGE_TYPE;
        // Album access stays inside the system picker. Only confirmed images are returned.
        options.maxSelectNumber = albumBatch ? ALBUM_LIMIT : BATCH_LIMIT;
        if (albumBatch) {
          options.isPhotoTakingSupported = false;
          options.isEditSupported = false;
          options.isOriginalSupported = true;
        }
        const selection = await new photoAccessHelper.PhotoViewPicker().select(options);
        uris = selection.photoUris;
      } else {
        const options = new picker.DocumentSelectOptions();
        options.maxSelectNumber = BATCH_LIMIT;
        const context = this.getUIContext().getHostContext() as common.UIAbilityContext;
        uris = await new picker.DocumentViewPicker(context).select(options);
      }
    } catch {
      // Cancellation must finish this request so the next tap can open the picker.
      uris = [];
    }
    result.handleFileList(uris);
  }

  onBackPress(): boolean {
    this.handleBack();
    return true;
  }

  private async handleBack(): Promise<void> {
    try {
      const handled = await this.controller.runJavaScript(
        'typeof window.mogeBack === "function" && !!window.mogeBack()'
      );
      if (handled === 'true') {
        return;
      }
    } catch {
      // The user may press Back while the page is still loading.
    }
    const context = this.getUIContext().getHostContext() as common.UIAbilityContext;
    try {
      await context.moveAbilityToBackground();
    } catch {
      console.warn('墨藏未能转入后台');
    }
  }

  build() {
    Web({ src: '', controller: this.controller })
      .width('100%')
      .height('100%')
      .backgroundColor('#0E0E0E')
      .javaScriptAccess(true)
      .domStorageAccess(true)
      .databaseAccess(true)
      .blockNetwork(true)
      .fileAccess(false)
      .zoomAccess(false)
      .onControllerAttached(() => this.loadGallery())
      .onShowFileSelector((event) => {
        if (!event) {
          return false;
        }
        this.chooseFiles(event.fileSelector.getAcceptType(), event.result);
        return true;
      })
  }
}
