/**
 * Logika decyzji o blokadzie polaczenia.
 *
 * <p>Walidacja IP ({@link pl.hukalan.antivpn.universal.check.IpValidator}), reguly detekcji
 * ({@link pl.hukalan.antivpn.universal.check.DetectionSettings}: flaga proxy, prog ryzyka
 * i lista typow) oraz wspolny silnik
 * sprawdzajacy ({@link pl.hukalan.antivpn.universal.check.CheckEngine}) realizujacy kolejnosc:
 * whitelist -> cache -> limit rownoleglych zapytan -> API.</p>
 */
package pl.hukalan.antivpn.universal.check;
