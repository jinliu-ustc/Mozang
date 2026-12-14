import { UIAbility } from '@kit.AbilityKit';
import { window } from '@kit.ArkUI';

const BACKGROUND = '#0E0E0E';

export default class EntryAbility extends UIAbility {
  onWindowStageCreate(stage: window.WindowStage): void {
    this.showGallery(stage);
  }

  private async showGallery(stage: window.WindowStage): Promise<void> {
    try {
      await stage.loadContent('pages/Index');
      const mainWindow = stage.getMainWindowSync();
      mainWindow.setWindowBackgroundColor(BACKGROUND);
      // Keep the app's controls clear of the status and gesture bars.
      await mainWindow.setWindowLayoutFullScreen(false);
      await mainWindow.setWindowSystemBarProperties({
        statusBarColor: BACKGROUND,
        statusBarContentColor: '#FFFFFF',
        navigationBarColor: BACKGROUND,
        navigationBarContentColor: '#FFFFFF'
      });
    } catch {
      console.error('墨藏窗口初始化未完成');
    }
  }
}
