import { ComponentFixture, TestBed } from '@angular/core/testing';
import { NoopAnimationsModule } from '@angular/platform-browser/animations';
import { TranslateModule } from '@ngx-translate/core';
import { of } from 'rxjs';

import { AvailabilityCalendarComponent } from './availability-calendar.component';
import { AvailabilityService } from '../services/availability.service';
import { AvailabilityResponse } from '../models/vehicle.model';

const dateOffset = (days: number): Date => {
  const d = new Date();
  d.setHours(0, 0, 0, 0);
  d.setDate(d.getDate() + days);
  return d;
};

const isoOffset = (days: number): string => {
  const d = dateOffset(days);
  const y = d.getFullYear();
  const m = String(d.getMonth() + 1).padStart(2, '0');
  const day = String(d.getDate()).padStart(2, '0');
  return `${y}-${m}-${day}`;
};

describe('AvailabilityCalendarComponent', () => {
  let component: AvailabilityCalendarComponent;
  let fixture: ComponentFixture<AvailabilityCalendarComponent>;
  let availabilityServiceSpy: jasmine.SpyObj<AvailabilityService>;

  const mockAvailability: AvailabilityResponse = {
    available: [
      { from: isoOffset(1), to: isoOffset(10) },
    ],
    unavailable: [
      { from: isoOffset(15), to: isoOffset(20), reason: 'RESERVED' },
    ],
  };

  beforeEach(async () => {
    availabilityServiceSpy = jasmine.createSpyObj('AvailabilityService', ['getAvailability']);
    availabilityServiceSpy.getAvailability.and.returnValue(of(mockAvailability));

    await TestBed.configureTestingModule({
      imports: [AvailabilityCalendarComponent, NoopAnimationsModule, TranslateModule.forRoot()],
      providers: [
        { provide: AvailabilityService, useValue: availabilityServiceSpy },
      ],
    }).compileComponents();

    fixture = TestBed.createComponent(AvailabilityCalendarComponent);
    component = fixture.componentInstance;
    component.availability = mockAvailability;
    fixture.detectChanges();
  });

  it('should create and initialize availability', () => {
    expect(component).toBeTruthy();
    expect(component.activeAvailability).toEqual(mockAvailability);
  });

  it('should mark unavailable days with calendar-date-unavailable', () => {
    const unavailableDate = dateOffset(17);
    const className = component.dateClass(unavailableDate, 'month');
    expect(className).toBe('calendar-date-unavailable');
  });

  it('should block past dates and unavailable dates with dateFilter', () => {
    const pastDate = new Date('2020-01-01T00:00:00');
    expect(component.dateFilter(pastDate)).toBeFalse();

    const unavailableDate = dateOffset(16);
    expect(component.dateFilter(unavailableDate)).toBeFalse();

    const futureAvailableDate = dateOffset(5);
    expect(component.dateFilter(futureAvailableDate)).toBeTrue();
  });

  it('should allow range selection and emit dateRangeChange', () => {
    spyOn(component.dateRangeChange, 'emit');

    const startDate = dateOffset(2);
    component.onDateSelected(startDate);
    expect(component.selectedRange.start).toEqual(startDate);
    expect(component.selectedRange.end).toBeNull();

    const endDate = dateOffset(6);
    component.onDateSelected(endDate);
    expect(component.selectedRange.end).toEqual(endDate);
    expect(component.dateRangeChange.emit).toHaveBeenCalledWith({
      start: startDate,
      end: endDate,
    });
  });

  it('should show tooltip for unavailable dates', () => {
    const unavail = dateOffset(15);
    component.evaluateStatus(unavail);

    expect(component.selectedStatus).toBe('UNAVAILABLE');
    expect(component.selectedTooltip).toContain(`Indisponible (réservé du ${isoOffset(15)} au ${isoOffset(20)})`);
  });
});
