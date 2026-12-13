/**
 * Warstwa przechowywania wynikow sprawdzen (cache).
 *
 * <p>Wspolny interfejs {@link pl.hukalan.antivpn.universal.cache.CacheStore} z dwiema
 * implementacjami: plikowa JSON ({@link pl.hukalan.antivpn.universal.cache.JsonCacheStore})
 * oraz MySQL ({@link pl.hukalan.antivpn.universal.cache.MysqlCacheStore}), a takze model
 * wpisu cache ({@link pl.hukalan.antivpn.universal.cache.CacheEntry}).</p>
 */
package pl.hukalan.antivpn.universal.cache;
