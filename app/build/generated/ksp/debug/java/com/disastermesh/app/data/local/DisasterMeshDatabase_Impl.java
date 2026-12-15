package com.disastermesh.app.data.local;

import androidx.annotation.NonNull;
import androidx.room.DatabaseConfiguration;
import androidx.room.InvalidationTracker;
import androidx.room.RoomDatabase;
import androidx.room.RoomOpenHelper;
import androidx.room.migration.AutoMigrationSpec;
import androidx.room.migration.Migration;
import androidx.room.util.DBUtil;
import androidx.room.util.TableInfo;
import androidx.sqlite.db.SupportSQLiteDatabase;
import androidx.sqlite.db.SupportSQLiteOpenHelper;
import java.lang.Class;
import java.lang.Override;
import java.lang.String;
import java.lang.SuppressWarnings;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import javax.annotation.processing.Generated;

@Generated("androidx.room.RoomProcessor")
@SuppressWarnings({"unchecked", "deprecation"})
public final class DisasterMeshDatabase_Impl extends DisasterMeshDatabase {
  private volatile MeshDao _meshDao;

  @Override
  @NonNull
  protected SupportSQLiteOpenHelper createOpenHelper(@NonNull final DatabaseConfiguration config) {
    final SupportSQLiteOpenHelper.Callback _openCallback = new RoomOpenHelper(config, new RoomOpenHelper.Delegate(1) {
      @Override
      public void createAllTables(@NonNull final SupportSQLiteDatabase db) {
        db.execSQL("CREATE TABLE IF NOT EXISTS `messages` (`id` TEXT NOT NULL, `type` TEXT NOT NULL, `payloadJson` TEXT NOT NULL, `lat` REAL NOT NULL, `lon` REAL NOT NULL, `createdAt` INTEGER NOT NULL, `ttl` INTEGER NOT NULL, `hopCount` INTEGER NOT NULL, `senderPubKey` TEXT NOT NULL, `signature` TEXT NOT NULL, `confidenceLevel` TEXT NOT NULL, `endorsementCount` INTEGER NOT NULL, `responderVerified` INTEGER NOT NULL, `priorityScore` REAL NOT NULL, `hopPath` TEXT NOT NULL, `receivedAt` INTEGER NOT NULL, `lastReceivedFromPeerId` TEXT, `expiresAt` INTEGER NOT NULL, PRIMARY KEY(`id`))");
        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_messages_id` ON `messages` (`id`)");
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_messages_type` ON `messages` (`type`)");
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_messages_createdAt` ON `messages` (`createdAt`)");
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_messages_priorityScore` ON `messages` (`priorityScore`)");
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_messages_expiresAt` ON `messages` (`expiresAt`)");
        db.execSQL("CREATE TABLE IF NOT EXISTS `endorsements` (`id` TEXT NOT NULL, `messageId` TEXT NOT NULL, `endorserPubKey` TEXT NOT NULL, `isResponder` INTEGER NOT NULL, `lat` REAL NOT NULL, `lon` REAL NOT NULL, `createdAt` INTEGER NOT NULL, `signature` TEXT NOT NULL, PRIMARY KEY(`id`))");
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_endorsements_messageId` ON `endorsements` (`messageId`)");
        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_endorsements_messageId_endorserPubKey` ON `endorsements` (`messageId`, `endorserPubKey`)");
        db.execSQL("CREATE TABLE IF NOT EXISTS `peers` (`endpointId` TEXT NOT NULL, `pubKey` TEXT NOT NULL, `displayName` TEXT NOT NULL, `lastSeenAt` INTEGER NOT NULL, `linkQuality` INTEGER NOT NULL, `isConnected` INTEGER NOT NULL, PRIMARY KEY(`endpointId`))");
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_peers_pubKey` ON `peers` (`pubKey`)");
        db.execSQL("CREATE TABLE IF NOT EXISTS `peer_stats` (`pubKey` TEXT NOT NULL, `totalMessages` INTEGER NOT NULL, `invalidSignatureCount` INTEGER NOT NULL, `mutedUntilMs` INTEGER NOT NULL, `reputationScore` REAL NOT NULL, `lastSeenAt` INTEGER NOT NULL, PRIMARY KEY(`pubKey`))");
        db.execSQL("CREATE TABLE IF NOT EXISTS room_master_table (id INTEGER PRIMARY KEY,identity_hash TEXT)");
        db.execSQL("INSERT OR REPLACE INTO room_master_table (id,identity_hash) VALUES(42, 'ce91374c88adde71351d2a676b6aec80')");
      }

      @Override
      public void dropAllTables(@NonNull final SupportSQLiteDatabase db) {
        db.execSQL("DROP TABLE IF EXISTS `messages`");
        db.execSQL("DROP TABLE IF EXISTS `endorsements`");
        db.execSQL("DROP TABLE IF EXISTS `peers`");
        db.execSQL("DROP TABLE IF EXISTS `peer_stats`");
        final List<? extends RoomDatabase.Callback> _callbacks = mCallbacks;
        if (_callbacks != null) {
          for (RoomDatabase.Callback _callback : _callbacks) {
            _callback.onDestructiveMigration(db);
          }
        }
      }

      @Override
      public void onCreate(@NonNull final SupportSQLiteDatabase db) {
        final List<? extends RoomDatabase.Callback> _callbacks = mCallbacks;
        if (_callbacks != null) {
          for (RoomDatabase.Callback _callback : _callbacks) {
            _callback.onCreate(db);
          }
        }
      }

      @Override
      public void onOpen(@NonNull final SupportSQLiteDatabase db) {
        mDatabase = db;
        internalInitInvalidationTracker(db);
        final List<? extends RoomDatabase.Callback> _callbacks = mCallbacks;
        if (_callbacks != null) {
          for (RoomDatabase.Callback _callback : _callbacks) {
            _callback.onOpen(db);
          }
        }
      }

      @Override
      public void onPreMigrate(@NonNull final SupportSQLiteDatabase db) {
        DBUtil.dropFtsSyncTriggers(db);
      }

      @Override
      public void onPostMigrate(@NonNull final SupportSQLiteDatabase db) {
      }

      @Override
      @NonNull
      public RoomOpenHelper.ValidationResult onValidateSchema(
          @NonNull final SupportSQLiteDatabase db) {
        final HashMap<String, TableInfo.Column> _columnsMessages = new HashMap<String, TableInfo.Column>(18);
        _columnsMessages.put("id", new TableInfo.Column("id", "TEXT", true, 1, null, TableInfo.CREATED_FROM_ENTITY));
        _columnsMessages.put("type", new TableInfo.Column("type", "TEXT", true, 0, null, TableInfo.CREATED_FROM_ENTITY));
        _columnsMessages.put("payloadJson", new TableInfo.Column("payloadJson", "TEXT", true, 0, null, TableInfo.CREATED_FROM_ENTITY));
        _columnsMessages.put("lat", new TableInfo.Column("lat", "REAL", true, 0, null, TableInfo.CREATED_FROM_ENTITY));
        _columnsMessages.put("lon", new TableInfo.Column("lon", "REAL", true, 0, null, TableInfo.CREATED_FROM_ENTITY));
        _columnsMessages.put("createdAt", new TableInfo.Column("createdAt", "INTEGER", true, 0, null, TableInfo.CREATED_FROM_ENTITY));
        _columnsMessages.put("ttl", new TableInfo.Column("ttl", "INTEGER", true, 0, null, TableInfo.CREATED_FROM_ENTITY));
        _columnsMessages.put("hopCount", new TableInfo.Column("hopCount", "INTEGER", true, 0, null, TableInfo.CREATED_FROM_ENTITY));
        _columnsMessages.put("senderPubKey", new TableInfo.Column("senderPubKey", "TEXT", true, 0, null, TableInfo.CREATED_FROM_ENTITY));
        _columnsMessages.put("signature", new TableInfo.Column("signature", "TEXT", true, 0, null, TableInfo.CREATED_FROM_ENTITY));
        _columnsMessages.put("confidenceLevel", new TableInfo.Column("confidenceLevel", "TEXT", true, 0, null, TableInfo.CREATED_FROM_ENTITY));
        _columnsMessages.put("endorsementCount", new TableInfo.Column("endorsementCount", "INTEGER", true, 0, null, TableInfo.CREATED_FROM_ENTITY));
        _columnsMessages.put("responderVerified", new TableInfo.Column("responderVerified", "INTEGER", true, 0, null, TableInfo.CREATED_FROM_ENTITY));
        _columnsMessages.put("priorityScore", new TableInfo.Column("priorityScore", "REAL", true, 0, null, TableInfo.CREATED_FROM_ENTITY));
        _columnsMessages.put("hopPath", new TableInfo.Column("hopPath", "TEXT", true, 0, null, TableInfo.CREATED_FROM_ENTITY));
        _columnsMessages.put("receivedAt", new TableInfo.Column("receivedAt", "INTEGER", true, 0, null, TableInfo.CREATED_FROM_ENTITY));
        _columnsMessages.put("lastReceivedFromPeerId", new TableInfo.Column("lastReceivedFromPeerId", "TEXT", false, 0, null, TableInfo.CREATED_FROM_ENTITY));
        _columnsMessages.put("expiresAt", new TableInfo.Column("expiresAt", "INTEGER", true, 0, null, TableInfo.CREATED_FROM_ENTITY));
        final HashSet<TableInfo.ForeignKey> _foreignKeysMessages = new HashSet<TableInfo.ForeignKey>(0);
        final HashSet<TableInfo.Index> _indicesMessages = new HashSet<TableInfo.Index>(5);
        _indicesMessages.add(new TableInfo.Index("index_messages_id", true, Arrays.asList("id"), Arrays.asList("ASC")));
        _indicesMessages.add(new TableInfo.Index("index_messages_type", false, Arrays.asList("type"), Arrays.asList("ASC")));
        _indicesMessages.add(new TableInfo.Index("index_messages_createdAt", false, Arrays.asList("createdAt"), Arrays.asList("ASC")));
        _indicesMessages.add(new TableInfo.Index("index_messages_priorityScore", false, Arrays.asList("priorityScore"), Arrays.asList("ASC")));
        _indicesMessages.add(new TableInfo.Index("index_messages_expiresAt", false, Arrays.asList("expiresAt"), Arrays.asList("ASC")));
        final TableInfo _infoMessages = new TableInfo("messages", _columnsMessages, _foreignKeysMessages, _indicesMessages);
        final TableInfo _existingMessages = TableInfo.read(db, "messages");
        if (!_infoMessages.equals(_existingMessages)) {
          return new RoomOpenHelper.ValidationResult(false, "messages(com.disastermesh.app.data.local.MessageEntity).\n"
                  + " Expected:\n" + _infoMessages + "\n"
                  + " Found:\n" + _existingMessages);
        }
        final HashMap<String, TableInfo.Column> _columnsEndorsements = new HashMap<String, TableInfo.Column>(8);
        _columnsEndorsements.put("id", new TableInfo.Column("id", "TEXT", true, 1, null, TableInfo.CREATED_FROM_ENTITY));
        _columnsEndorsements.put("messageId", new TableInfo.Column("messageId", "TEXT", true, 0, null, TableInfo.CREATED_FROM_ENTITY));
        _columnsEndorsements.put("endorserPubKey", new TableInfo.Column("endorserPubKey", "TEXT", true, 0, null, TableInfo.CREATED_FROM_ENTITY));
        _columnsEndorsements.put("isResponder", new TableInfo.Column("isResponder", "INTEGER", true, 0, null, TableInfo.CREATED_FROM_ENTITY));
        _columnsEndorsements.put("lat", new TableInfo.Column("lat", "REAL", true, 0, null, TableInfo.CREATED_FROM_ENTITY));
        _columnsEndorsements.put("lon", new TableInfo.Column("lon", "REAL", true, 0, null, TableInfo.CREATED_FROM_ENTITY));
        _columnsEndorsements.put("createdAt", new TableInfo.Column("createdAt", "INTEGER", true, 0, null, TableInfo.CREATED_FROM_ENTITY));
        _columnsEndorsements.put("signature", new TableInfo.Column("signature", "TEXT", true, 0, null, TableInfo.CREATED_FROM_ENTITY));
        final HashSet<TableInfo.ForeignKey> _foreignKeysEndorsements = new HashSet<TableInfo.ForeignKey>(0);
        final HashSet<TableInfo.Index> _indicesEndorsements = new HashSet<TableInfo.Index>(2);
        _indicesEndorsements.add(new TableInfo.Index("index_endorsements_messageId", false, Arrays.asList("messageId"), Arrays.asList("ASC")));
        _indicesEndorsements.add(new TableInfo.Index("index_endorsements_messageId_endorserPubKey", true, Arrays.asList("messageId", "endorserPubKey"), Arrays.asList("ASC", "ASC")));
        final TableInfo _infoEndorsements = new TableInfo("endorsements", _columnsEndorsements, _foreignKeysEndorsements, _indicesEndorsements);
        final TableInfo _existingEndorsements = TableInfo.read(db, "endorsements");
        if (!_infoEndorsements.equals(_existingEndorsements)) {
          return new RoomOpenHelper.ValidationResult(false, "endorsements(com.disastermesh.app.data.local.EndorsementEntity).\n"
                  + " Expected:\n" + _infoEndorsements + "\n"
                  + " Found:\n" + _existingEndorsements);
        }
        final HashMap<String, TableInfo.Column> _columnsPeers = new HashMap<String, TableInfo.Column>(6);
        _columnsPeers.put("endpointId", new TableInfo.Column("endpointId", "TEXT", true, 1, null, TableInfo.CREATED_FROM_ENTITY));
        _columnsPeers.put("pubKey", new TableInfo.Column("pubKey", "TEXT", true, 0, null, TableInfo.CREATED_FROM_ENTITY));
        _columnsPeers.put("displayName", new TableInfo.Column("displayName", "TEXT", true, 0, null, TableInfo.CREATED_FROM_ENTITY));
        _columnsPeers.put("lastSeenAt", new TableInfo.Column("lastSeenAt", "INTEGER", true, 0, null, TableInfo.CREATED_FROM_ENTITY));
        _columnsPeers.put("linkQuality", new TableInfo.Column("linkQuality", "INTEGER", true, 0, null, TableInfo.CREATED_FROM_ENTITY));
        _columnsPeers.put("isConnected", new TableInfo.Column("isConnected", "INTEGER", true, 0, null, TableInfo.CREATED_FROM_ENTITY));
        final HashSet<TableInfo.ForeignKey> _foreignKeysPeers = new HashSet<TableInfo.ForeignKey>(0);
        final HashSet<TableInfo.Index> _indicesPeers = new HashSet<TableInfo.Index>(1);
        _indicesPeers.add(new TableInfo.Index("index_peers_pubKey", false, Arrays.asList("pubKey"), Arrays.asList("ASC")));
        final TableInfo _infoPeers = new TableInfo("peers", _columnsPeers, _foreignKeysPeers, _indicesPeers);
        final TableInfo _existingPeers = TableInfo.read(db, "peers");
        if (!_infoPeers.equals(_existingPeers)) {
          return new RoomOpenHelper.ValidationResult(false, "peers(com.disastermesh.app.data.local.PeerEntity).\n"
                  + " Expected:\n" + _infoPeers + "\n"
                  + " Found:\n" + _existingPeers);
        }
        final HashMap<String, TableInfo.Column> _columnsPeerStats = new HashMap<String, TableInfo.Column>(6);
        _columnsPeerStats.put("pubKey", new TableInfo.Column("pubKey", "TEXT", true, 1, null, TableInfo.CREATED_FROM_ENTITY));
        _columnsPeerStats.put("totalMessages", new TableInfo.Column("totalMessages", "INTEGER", true, 0, null, TableInfo.CREATED_FROM_ENTITY));
        _columnsPeerStats.put("invalidSignatureCount", new TableInfo.Column("invalidSignatureCount", "INTEGER", true, 0, null, TableInfo.CREATED_FROM_ENTITY));
        _columnsPeerStats.put("mutedUntilMs", new TableInfo.Column("mutedUntilMs", "INTEGER", true, 0, null, TableInfo.CREATED_FROM_ENTITY));
        _columnsPeerStats.put("reputationScore", new TableInfo.Column("reputationScore", "REAL", true, 0, null, TableInfo.CREATED_FROM_ENTITY));
        _columnsPeerStats.put("lastSeenAt", new TableInfo.Column("lastSeenAt", "INTEGER", true, 0, null, TableInfo.CREATED_FROM_ENTITY));
        final HashSet<TableInfo.ForeignKey> _foreignKeysPeerStats = new HashSet<TableInfo.ForeignKey>(0);
        final HashSet<TableInfo.Index> _indicesPeerStats = new HashSet<TableInfo.Index>(0);
        final TableInfo _infoPeerStats = new TableInfo("peer_stats", _columnsPeerStats, _foreignKeysPeerStats, _indicesPeerStats);
        final TableInfo _existingPeerStats = TableInfo.read(db, "peer_stats");
        if (!_infoPeerStats.equals(_existingPeerStats)) {
          return new RoomOpenHelper.ValidationResult(false, "peer_stats(com.disastermesh.app.data.local.PeerStatsEntity).\n"
                  + " Expected:\n" + _infoPeerStats + "\n"
                  + " Found:\n" + _existingPeerStats);
        }
        return new RoomOpenHelper.ValidationResult(true, null);
      }
    }, "ce91374c88adde71351d2a676b6aec80", "eeeeef61f42bd7f008c706c96ff8ee2b");
    final SupportSQLiteOpenHelper.Configuration _sqliteConfig = SupportSQLiteOpenHelper.Configuration.builder(config.context).name(config.name).callback(_openCallback).build();
    final SupportSQLiteOpenHelper _helper = config.sqliteOpenHelperFactory.create(_sqliteConfig);
    return _helper;
  }

  @Override
  @NonNull
  protected InvalidationTracker createInvalidationTracker() {
    final HashMap<String, String> _shadowTablesMap = new HashMap<String, String>(0);
    final HashMap<String, Set<String>> _viewTables = new HashMap<String, Set<String>>(0);
    return new InvalidationTracker(this, _shadowTablesMap, _viewTables, "messages","endorsements","peers","peer_stats");
  }

  @Override
  public void clearAllTables() {
    super.assertNotMainThread();
    final SupportSQLiteDatabase _db = super.getOpenHelper().getWritableDatabase();
    try {
      super.beginTransaction();
      _db.execSQL("DELETE FROM `messages`");
      _db.execSQL("DELETE FROM `endorsements`");
      _db.execSQL("DELETE FROM `peers`");
      _db.execSQL("DELETE FROM `peer_stats`");
      super.setTransactionSuccessful();
    } finally {
      super.endTransaction();
      _db.query("PRAGMA wal_checkpoint(FULL)").close();
      if (!_db.inTransaction()) {
        _db.execSQL("VACUUM");
      }
    }
  }

  @Override
  @NonNull
  protected Map<Class<?>, List<Class<?>>> getRequiredTypeConverters() {
    final HashMap<Class<?>, List<Class<?>>> _typeConvertersMap = new HashMap<Class<?>, List<Class<?>>>();
    _typeConvertersMap.put(MeshDao.class, MeshDao_Impl.getRequiredConverters());
    return _typeConvertersMap;
  }

  @Override
  @NonNull
  public Set<Class<? extends AutoMigrationSpec>> getRequiredAutoMigrationSpecs() {
    final HashSet<Class<? extends AutoMigrationSpec>> _autoMigrationSpecsSet = new HashSet<Class<? extends AutoMigrationSpec>>();
    return _autoMigrationSpecsSet;
  }

  @Override
  @NonNull
  public List<Migration> getAutoMigrations(
      @NonNull final Map<Class<? extends AutoMigrationSpec>, AutoMigrationSpec> autoMigrationSpecs) {
    final List<Migration> _autoMigrations = new ArrayList<Migration>();
    return _autoMigrations;
  }

  @Override
  public MeshDao meshDao() {
    if (_meshDao != null) {
      return _meshDao;
    } else {
      synchronized(this) {
        if(_meshDao == null) {
          _meshDao = new MeshDao_Impl(this);
        }
        return _meshDao;
      }
    }
  }
}
