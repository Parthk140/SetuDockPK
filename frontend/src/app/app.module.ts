import { NgModule, APP_INITIALIZER } from '@angular/core';
import { BrowserModule } from '@angular/platform-browser';
import { BrowserAnimationsModule } from '@angular/platform-browser/animations';
import { HttpClientModule, HTTP_INTERCEPTORS } from '@angular/common/http';
import { ApiTokenInterceptor, loadApiToken } from './services/api-token';
import { ReactiveFormsModule, FormsModule } from '@angular/forms';
import { RouterModule, Routes } from '@angular/router';

// Material Design Modules
import { MatToolbarModule } from '@angular/material/toolbar';
import { MatSidenavModule } from '@angular/material/sidenav';
import { MatButtonModule } from '@angular/material/button';
import { MatIconModule } from '@angular/material/icon';
import { MatListModule } from '@angular/material/list';
import { MatCardModule } from '@angular/material/card';
import { MatTableModule } from '@angular/material/table';
import { MatPaginatorModule } from '@angular/material/paginator';
import { MatSortModule } from '@angular/material/sort';
import { MatDialogModule } from '@angular/material/dialog';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { MatSelectModule } from '@angular/material/select';
import { MatCheckboxModule } from '@angular/material/checkbox';
import { MatProgressBarModule } from '@angular/material/progress-bar';
import { MatProgressSpinnerModule } from '@angular/material/progress-spinner';
import { MatSnackBarModule } from '@angular/material/snack-bar';
import { MatTabsModule } from '@angular/material/tabs';
import { MatExpansionModule } from '@angular/material/expansion';
import { MatChipsModule } from '@angular/material/chips';
import { MatMenuModule } from '@angular/material/menu';
import { MatTooltipModule } from '@angular/material/tooltip';
import { MatSlideToggleModule } from '@angular/material/slide-toggle';
import { MatSliderModule } from '@angular/material/slider';
import { MatDividerModule } from '@angular/material/divider';
import { MatBadgeModule } from '@angular/material/badge';
import { MatAutocompleteModule } from '@angular/material/autocomplete';
import { MatDatepickerModule } from '@angular/material/datepicker';
import { MatNativeDateModule } from '@angular/material/core';
import { MatRadioModule } from '@angular/material/radio';

// Chart.js Module
import { NgChartsModule } from 'ng2-charts';

// Components
import { AppComponent } from './app.component';
import { DashboardComponent } from './components/dashboard/dashboard.component';
import { LandingComponent } from './components/landing/landing.component';
import { ContainerListComponent, DeleteConfirmDialogComponent } from './components/container-list/container-list.component';
import { ImagesComponent } from './components/images/images.component';
import { ContainerDetailsComponent } from './components/container-details/container-details.component';
import { FileExplorerComponent } from './components/file-explorer/file-explorer.component';
import { LogViewerComponent } from './components/log-viewer/log-viewer.component';
import { CpuUsageComponent } from './components/cpu-usage/cpu-usage.component';
import { FileEditorComponent } from './components/file-editor/file-editor.component';
import { AIPanelComponent } from './components/ai-panel/ai-panel.component';
import { CliComponent } from './components/cli/cli.component';
import { IDEIntegrationComponent } from './components/ide-integration/ide-integration.component';
import { DecompileViewerComponent } from './components/decompile-viewer/decompile-viewer.component';
import { ExportImportComponent } from './components/export-import/export-import.component';
import { SettingsComponent } from './components/settings/settings.component';
import { AIConfigDialogComponent } from './components/ai-config-dialog/ai-config-dialog.component';
import { VMSettingsComponent } from './components/vm-settings/vm-settings.component';
import { StatusIndicatorComponent } from './components/status-indicator/status-indicator.component';
import { FirstTimeSetupComponent } from './components/first-time-setup/first-time-setup.component';
import { DockerSetupComponent } from './components/docker-setup/docker-setup.component';
import { SetupComponent } from './components/setup/setup.component';
import { AIConfigContentComponent } from './components/ai-config-content/ai-config-content.component';

// Routes
const routes: Routes = [
  { path: '', component: SetupComponent },
  { path: 'setup', component: SetupComponent },
  { path: 'dashboard', component: DashboardComponent },
  { path: 'containers', component: ContainerListComponent },
  { path: 'containers/:id', component: ContainerDetailsComponent },
  { path: 'images', component: ImagesComponent },
  { path: 'cpu', component: CpuUsageComponent },
  { path: 'ai', component: AIPanelComponent },
  { path: 'ide', component: IDEIntegrationComponent },
  { path: 'export-import', component: ExportImportComponent },
  { path: 'settings', component: SettingsComponent },
  { path: 'vm-settings', component: VMSettingsComponent }
];

@NgModule({
  declarations: [
    AppComponent,
    DashboardComponent,
    LandingComponent,
    ContainerListComponent,
    DeleteConfirmDialogComponent,
    ImagesComponent,
    ContainerDetailsComponent,
    FileExplorerComponent,
    LogViewerComponent,
    CpuUsageComponent,
    FileEditorComponent,
    AIPanelComponent,
    CliComponent,
    IDEIntegrationComponent,
    DecompileViewerComponent,
    ExportImportComponent,
    SettingsComponent,
    AIConfigDialogComponent,
    VMSettingsComponent,
    StatusIndicatorComponent,
    FirstTimeSetupComponent,
    DockerSetupComponent,
    SetupComponent,
    AIConfigContentComponent
  ],
  imports: [
    BrowserModule,
    BrowserAnimationsModule,
    HttpClientModule,
    ReactiveFormsModule,
    FormsModule,
    RouterModule.forRoot(routes),
    
    // Material Design
    MatToolbarModule,
    MatSidenavModule,
    MatButtonModule,
    MatIconModule,
    MatListModule,
    MatCardModule,
    MatTableModule,
    MatPaginatorModule,
    MatSortModule,
    MatDialogModule,
    MatFormFieldModule,
    MatInputModule,
    MatSelectModule,
    MatCheckboxModule,
    MatProgressBarModule,
    MatProgressSpinnerModule,
    MatSnackBarModule,
    MatTabsModule,
    MatExpansionModule,
    MatChipsModule,
    MatMenuModule,
    MatTooltipModule,
    MatSlideToggleModule,
    MatSliderModule,
    MatDividerModule,
    MatBadgeModule,
    MatAutocompleteModule,
    MatDatepickerModule,
    MatNativeDateModule,
    MatRadioModule,
    
    // Charts
    NgChartsModule
  ],
  providers: [
    { provide: APP_INITIALIZER, useFactory: loadApiToken, multi: true },
    { provide: HTTP_INTERCEPTORS, useClass: ApiTokenInterceptor, multi: true }
  ],
  bootstrap: [AppComponent]
})
export class AppModule { }
