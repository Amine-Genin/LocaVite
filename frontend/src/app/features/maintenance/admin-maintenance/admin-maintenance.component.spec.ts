import { ComponentFixture, TestBed } from '@angular/core/testing';
import { NoopAnimationsModule } from '@angular/platform-browser/animations';
import { MatDialog } from '@angular/material/dialog';
import { MatSnackBar } from '@angular/material/snack-bar';
import { of } from 'rxjs';
import { AdminMaintenanceComponent } from './admin-maintenance.component';
import { Maintenance, MaintenanceRequest } from '../models/maintenance.model';
import { MaintenanceService } from '../services/maintenance.service';
import { FleetService } from '../../vehicles/services/fleet.service';

describe('AdminMaintenanceComponent', () => {
  let fixture: ComponentFixture<AdminMaintenanceComponent>;
  let component: AdminMaintenanceComponent;
  let maintenanceService: jasmine.SpyObj<MaintenanceService>;
  let fleetService: jasmine.SpyObj<FleetService>;
  let dialog: jasmine.SpyObj<MatDialog>;
  let snackBar: jasmine.SpyObj<MatSnackBar>;

  const date = new Date();
  const iso = (offset: number) => {
    const value = new Date(date.getFullYear(), date.getMonth(), date.getDate() + offset);
    return `${value.getFullYear()}-${String(value.getMonth() + 1).padStart(2, '0')}-${String(value.getDate()).padStart(2, '0')}`;
  };
  const planned: Maintenance = {
    id: 8,
    vehicleId: 12,
    type: 'PREVENTIVE',
    dateDebut: iso(5),
    dateFin: iso(5),
    kilometrage: 25000,
    cout: 450,
    statut: 'PLANNED',
    documents: [],
  };

  beforeEach(async () => {
    maintenanceService = jasmine.createSpyObj('MaintenanceService', [
      'getAll',
      'create',
      'update',
      'complete',
      'cancel',
      'uploadDocument',
      'getDocumentUrl',
    ]);
    fleetService = jasmine.createSpyObj('FleetService', ['getAll']);
    dialog = jasmine.createSpyObj('MatDialog', ['open']);
    snackBar = jasmine.createSpyObj('MatSnackBar', ['open']);
    maintenanceService.getAll.and.returnValue(
      of({
        content: [planned],
        totalElements: 1,
        totalPages: 1,
        size: 500,
        number: 0,
      }),
    );
    fleetService.getAll.and.returnValue(
      of([
        {
          id: 12,
          matricule: 'TEST-12',
          marque: 'Dacia',
          modele: 'Duster',
          annee: 2024,
          categorie: 'SUV',
          statut: 'PUBLISHED',
          ville: 'Rabat',
          localisationActuelle: 'Rabat',
          kilometrage: 24000,
          revenusMois: 0,
          revenusAnnee: 0,
          tauxOccupation: 0,
          agenceId: 1,
        },
      ]),
    );

    await TestBed.configureTestingModule({
      imports: [AdminMaintenanceComponent, NoopAnimationsModule],
      providers: [
        { provide: MaintenanceService, useValue: maintenanceService },
        { provide: FleetService, useValue: fleetService },
        { provide: MatDialog, useValue: dialog },
        { provide: MatSnackBar, useValue: snackBar },
      ],
    })
      .overrideComponent(AdminMaintenanceComponent, {
        set: {
          providers: [
            { provide: MatDialog, useValue: dialog },
            { provide: MatSnackBar, useValue: snackBar },
          ],
        },
      })
      .compileComponents();
    fixture = TestBed.createComponent(AdminMaintenanceComponent);
    component = fixture.componentInstance;
    fixture.detectChanges();
  });

  it('loads maintenance rows and calculates upcoming alerts', () => {
    expect(maintenanceService.getAll).toHaveBeenCalled();
    expect(fixture.nativeElement.querySelector('[data-testid="maintenance-row-8"]')).toBeTruthy();
    expect(component.alerts().upcoming).toBe(1);
    expect(component.vehicleName(12)).toContain('Dacia Duster');
  });

  it('refreshes the list and alerts after creating a maintenance', () => {
    const request: MaintenanceRequest = {
      vehicleId: 12,
      type: 'PREVENTIVE',
      dateDebut: iso(10),
      dateFin: iso(10),
      kilometrage: 26000,
      statut: 'PLANNED',
    };
    const newMaintenance = { ...planned, id: 9, dateDebut: request.dateDebut };
    maintenanceService.create.and.returnValue(of(newMaintenance));
    maintenanceService.getAll.and.returnValue(
      of({
        content: [planned, newMaintenance],
        totalElements: 2,
        totalPages: 1,
        size: 500,
        number: 0,
      }),
    );
    dialog.open.and.returnValue({
      afterClosed: () => of({ request, files: [] }),
    } as never);

    component.openForm();

    expect(maintenanceService.create).toHaveBeenCalledWith(request);
    expect(maintenanceService.getAll).toHaveBeenCalledTimes(2);
    expect(component.alerts().upcoming).toBe(2);
    expect(snackBar.open).toHaveBeenCalledWith('Maintenance enregistrée.', 'OK', {
      duration: 2500,
    });
  });

  it('shows matching maintenance events in the calendar view', () => {
    component.setView('calendar');
    fixture.detectChanges();
    expect(
      fixture.nativeElement.querySelector('[data-testid="maintenance-calendar"]'),
    ).toBeTruthy();
    expect(fixture.nativeElement.textContent).toContain('Dacia Duster');
  });
});
