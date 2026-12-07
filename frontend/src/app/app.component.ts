import { Component, inject, OnInit, signal } from '@angular/core';
import { NavigationEnd, Router, RouterLink, RouterOutlet } from '@angular/router';
import { BidiModule } from '@angular/cdk/bidi';
import { TranslateModule } from '@ngx-translate/core';
import { filter } from 'rxjs';
import { LanguageService } from './core/i18n/language.service';
import { NetworkService } from './core/services/network.service';
import { OfflineSyncService } from './core/services/offline-sync.service';
import { PushNotificationService } from './core/services/push-notification.service';
import { PwaInstallPromptComponent } from './shared/components/pwa-install-prompt/pwa-install-prompt.component';
import { PushPermissionPromptComponent } from './shared/components/push-permission-prompt/push-permission-prompt.component';
import { OfflineConflictBannerComponent } from './shared/components/offline-conflict-banner/offline-conflict-banner.component';
import { NavbarComponent } from './shared/components/navbar/navbar.component';
import { ChatbotWidgetComponent } from './shared/components/chatbot-widget/chatbot-widget.component';

@Component({
  selector: 'app-root',
  standalone: true,
  imports: [
    RouterOutlet,
    RouterLink,
    BidiModule,
    TranslateModule,
    PwaInstallPromptComponent,
    PushPermissionPromptComponent,
    OfflineConflictBannerComponent,
    NavbarComponent,
    ChatbotWidgetComponent,
  ],
  templateUrl: './app.component.html',
  styleUrl: './app.component.scss',
  host: {
    '[attr.dir]': 'langService.direction()',
    '[attr.lang]': 'langService.currentLang()',
  },
})
export class AppComponent implements OnInit {
  title = 'locavite';
  langService = inject(LanguageService);
  networkService = inject(NetworkService);
  offlineSync = inject(OfflineSyncService);
  private pushService = inject(PushNotificationService);
  private router = inject(Router);

  showNavbar = signal(!this.isAuthRoute(this.router.url));

  ngOnInit(): void {
    this.langService.init();
    this.pushService.init();
    this.offlineSync.init();
    this.router.events
      .pipe(filter((event): event is NavigationEnd => event instanceof NavigationEnd))
      .subscribe((event) => {
        this.showNavbar.set(!this.isAuthRoute(event.urlAfterRedirects));
      });
  }

  private isAuthRoute(url: string): boolean {
    const clean = url.split('?')[0];
    return clean === '/login' || clean === '/register';
  }
}
