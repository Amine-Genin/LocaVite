import {
  AfterViewInit,
  Component,
  ElementRef,
  Input,
  OnChanges,
  OnDestroy,
  SimpleChanges,
  ViewChild,
} from '@angular/core';
import { CommonModule } from '@angular/common';
import * as L from 'leaflet';
import { FleetLocation } from '../../vehicles/services/fleet.service';

@Component({
  selector: 'app-fleet-map',
  standalone: true,
  imports: [CommonModule],
  templateUrl: './fleet-map.component.html',
  styleUrl: './fleet-map.component.scss',
})
export class FleetMapComponent implements AfterViewInit, OnChanges, OnDestroy {
  @Input() locations: FleetLocation[] = [];
  @Input() loading = false;
  @ViewChild('mapElement', { static: true }) private mapElement!: ElementRef<HTMLDivElement>;

  private map: L.Map | null = null;
  private markers: L.LayerGroup | null = null;

  ngAfterViewInit(): void {
    if (typeof window === 'undefined') {
      return;
    }

    this.map = L.map(this.mapElement.nativeElement).setView([31.7917, -7.0926], 5);
    L.tileLayer('https://{s}.tile.openstreetmap.org/{z}/{x}/{y}.png', {
      attribution: '&copy; OpenStreetMap contributors',
      maxZoom: 19,
    }).addTo(this.map);
    this.markers = L.layerGroup().addTo(this.map);
    this.renderMarkers();
  }

  ngOnChanges(changes: SimpleChanges): void {
    if (changes['locations']) {
      this.renderMarkers();
    }
  }

  ngOnDestroy(): void {
    this.map?.remove();
    this.map = null;
    this.markers = null;
  }

  private renderMarkers(): void {
    if (!this.map || !this.markers) {
      return;
    }

    this.markers.clearLayers();
    const points: L.LatLngExpression[] = [];
    for (const location of this.locations) {
      const position: L.LatLngExpression = [location.latitude, location.longitude];
      points.push(position);
      L.circleMarker(position, {
        radius: 9,
        color: location.alerts.length ? '#b42318' : '#176a50',
        fillColor: location.alerts.length ? '#fda29b' : '#6ce9a6',
        fillOpacity: 0.9,
        weight: 2,
      })
        .bindPopup(this.createPopup(location))
        .addTo(this.markers);
    }

    if (points.length === 1) {
      this.map.setView(points[0], 11);
    } else if (points.length > 1) {
      this.map.fitBounds(L.latLngBounds(points), { padding: [24, 24] });
    }
  }

  private createPopup(location: FleetLocation): HTMLElement {
    const content = document.createElement('div');
    const title = document.createElement('strong');
    title.textContent = location.vehicleLabel;
    const speed = document.createElement('p');
    speed.textContent = `Vitesse : ${location.speedKmh} km/h`;
    const updated = document.createElement('p');
    updated.textContent = `Dernière position : ${new Date(location.capturedAt).toLocaleString()}`;
    content.append(title, speed, updated);

    for (const alert of location.alerts) {
      const alertText = document.createElement('p');
      alertText.textContent = `Alerte : ${alert.message}`;
      content.append(alertText);
    }
    return content;
  }
}
