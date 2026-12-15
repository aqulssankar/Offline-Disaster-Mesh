package com.disastermesh.app.data.local;

import android.database.Cursor;
import android.os.CancellationSignal;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.room.CoroutinesRoom;
import androidx.room.EntityInsertionAdapter;
import androidx.room.RoomDatabase;
import androidx.room.RoomSQLiteQuery;
import androidx.room.SharedSQLiteStatement;
import androidx.room.util.CursorUtil;
import androidx.room.util.DBUtil;
import androidx.room.util.StringUtil;
import androidx.sqlite.db.SupportSQLiteStatement;
import com.disastermesh.app.data.model.ConfidenceLevel;
import com.disastermesh.app.data.model.MessageType;
import com.disastermesh.app.data.model.SummaryVectorEntry;
import java.lang.Class;
import java.lang.Exception;
import java.lang.Integer;
import java.lang.Long;
import java.lang.Object;
import java.lang.Override;
import java.lang.String;
import java.lang.StringBuilder;
import java.lang.SuppressWarnings;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.Callable;
import javax.annotation.processing.Generated;
import kotlin.Unit;
import kotlin.coroutines.Continuation;
import kotlinx.coroutines.flow.Flow;

@Generated("androidx.room.RoomProcessor")
@SuppressWarnings({"unchecked", "deprecation"})
public final class MeshDao_Impl implements MeshDao {
  private final RoomDatabase __db;

  private final EntityInsertionAdapter<MessageEntity> __insertionAdapterOfMessageEntity;

  private final MeshTypeConverters __meshTypeConverters = new MeshTypeConverters();

  private final EntityInsertionAdapter<EndorsementEntity> __insertionAdapterOfEndorsementEntity;

  private final EntityInsertionAdapter<PeerEntity> __insertionAdapterOfPeerEntity;

  private final EntityInsertionAdapter<PeerStatsEntity> __insertionAdapterOfPeerStatsEntity;

  private final SharedSQLiteStatement __preparedStmtOfUpdateMessageStatus;

  private final SharedSQLiteStatement __preparedStmtOfExpireOldMessages;

  private final SharedSQLiteStatement __preparedStmtOfClearAllMessages;

  private final SharedSQLiteStatement __preparedStmtOfClearAllEndorsements;

  private final SharedSQLiteStatement __preparedStmtOfMarkAllPeersDisconnected;

  public MeshDao_Impl(@NonNull final RoomDatabase __db) {
    this.__db = __db;
    this.__insertionAdapterOfMessageEntity = new EntityInsertionAdapter<MessageEntity>(__db) {
      @Override
      @NonNull
      protected String createQuery() {
        return "INSERT OR REPLACE INTO `messages` (`id`,`type`,`payloadJson`,`lat`,`lon`,`createdAt`,`ttl`,`hopCount`,`senderPubKey`,`signature`,`confidenceLevel`,`endorsementCount`,`responderVerified`,`priorityScore`,`hopPath`,`receivedAt`,`lastReceivedFromPeerId`,`expiresAt`) VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)";
      }

      @Override
      protected void bind(@NonNull final SupportSQLiteStatement statement,
          @NonNull final MessageEntity entity) {
        statement.bindString(1, entity.getId());
        final String _tmp = __meshTypeConverters.fromMessageType(entity.getType());
        statement.bindString(2, _tmp);
        statement.bindString(3, entity.getPayloadJson());
        statement.bindDouble(4, entity.getLat());
        statement.bindDouble(5, entity.getLon());
        statement.bindLong(6, entity.getCreatedAt());
        statement.bindLong(7, entity.getTtl());
        statement.bindLong(8, entity.getHopCount());
        statement.bindString(9, entity.getSenderPubKey());
        statement.bindString(10, entity.getSignature());
        final String _tmp_1 = __meshTypeConverters.fromConfidenceLevel(entity.getConfidenceLevel());
        statement.bindString(11, _tmp_1);
        statement.bindLong(12, entity.getEndorsementCount());
        final int _tmp_2 = entity.getResponderVerified() ? 1 : 0;
        statement.bindLong(13, _tmp_2);
        statement.bindDouble(14, entity.getPriorityScore());
        statement.bindString(15, entity.getHopPath());
        statement.bindLong(16, entity.getReceivedAt());
        if (entity.getLastReceivedFromPeerId() == null) {
          statement.bindNull(17);
        } else {
          statement.bindString(17, entity.getLastReceivedFromPeerId());
        }
        statement.bindLong(18, entity.getExpiresAt());
      }
    };
    this.__insertionAdapterOfEndorsementEntity = new EntityInsertionAdapter<EndorsementEntity>(__db) {
      @Override
      @NonNull
      protected String createQuery() {
        return "INSERT OR IGNORE INTO `endorsements` (`id`,`messageId`,`endorserPubKey`,`isResponder`,`lat`,`lon`,`createdAt`,`signature`) VALUES (?,?,?,?,?,?,?,?)";
      }

      @Override
      protected void bind(@NonNull final SupportSQLiteStatement statement,
          @NonNull final EndorsementEntity entity) {
        statement.bindString(1, entity.getId());
        statement.bindString(2, entity.getMessageId());
        statement.bindString(3, entity.getEndorserPubKey());
        final int _tmp = entity.isResponder() ? 1 : 0;
        statement.bindLong(4, _tmp);
        statement.bindDouble(5, entity.getLat());
        statement.bindDouble(6, entity.getLon());
        statement.bindLong(7, entity.getCreatedAt());
        statement.bindString(8, entity.getSignature());
      }
    };
    this.__insertionAdapterOfPeerEntity = new EntityInsertionAdapter<PeerEntity>(__db) {
      @Override
      @NonNull
      protected String createQuery() {
        return "INSERT OR REPLACE INTO `peers` (`endpointId`,`pubKey`,`displayName`,`lastSeenAt`,`linkQuality`,`isConnected`) VALUES (?,?,?,?,?,?)";
      }

      @Override
      protected void bind(@NonNull final SupportSQLiteStatement statement,
          @NonNull final PeerEntity entity) {
        statement.bindString(1, entity.getEndpointId());
        statement.bindString(2, entity.getPubKey());
        statement.bindString(3, entity.getDisplayName());
        statement.bindLong(4, entity.getLastSeenAt());
        statement.bindLong(5, entity.getLinkQuality());
        final int _tmp = entity.isConnected() ? 1 : 0;
        statement.bindLong(6, _tmp);
      }
    };
    this.__insertionAdapterOfPeerStatsEntity = new EntityInsertionAdapter<PeerStatsEntity>(__db) {
      @Override
      @NonNull
      protected String createQuery() {
        return "INSERT OR REPLACE INTO `peer_stats` (`pubKey`,`totalMessages`,`invalidSignatureCount`,`mutedUntilMs`,`reputationScore`,`lastSeenAt`) VALUES (?,?,?,?,?,?)";
      }

      @Override
      protected void bind(@NonNull final SupportSQLiteStatement statement,
          @NonNull final PeerStatsEntity entity) {
        statement.bindString(1, entity.getPubKey());
        statement.bindLong(2, entity.getTotalMessages());
        statement.bindLong(3, entity.getInvalidSignatureCount());
        statement.bindLong(4, entity.getMutedUntilMs());
        statement.bindDouble(5, entity.getReputationScore());
        statement.bindLong(6, entity.getLastSeenAt());
      }
    };
    this.__preparedStmtOfUpdateMessageStatus = new SharedSQLiteStatement(__db) {
      @Override
      @NonNull
      public String createQuery() {
        final String _query = "UPDATE messages SET confidenceLevel = ?, endorsementCount = ?, responderVerified = ?, priorityScore = ? WHERE id = ?";
        return _query;
      }
    };
    this.__preparedStmtOfExpireOldMessages = new SharedSQLiteStatement(__db) {
      @Override
      @NonNull
      public String createQuery() {
        final String _query = "DELETE FROM messages WHERE expiresAt < ? AND NOT (type = ? AND responderVerified = 1)";
        return _query;
      }
    };
    this.__preparedStmtOfClearAllMessages = new SharedSQLiteStatement(__db) {
      @Override
      @NonNull
      public String createQuery() {
        final String _query = "DELETE FROM messages";
        return _query;
      }
    };
    this.__preparedStmtOfClearAllEndorsements = new SharedSQLiteStatement(__db) {
      @Override
      @NonNull
      public String createQuery() {
        final String _query = "DELETE FROM endorsements";
        return _query;
      }
    };
    this.__preparedStmtOfMarkAllPeersDisconnected = new SharedSQLiteStatement(__db) {
      @Override
      @NonNull
      public String createQuery() {
        final String _query = "UPDATE peers SET isConnected = 0";
        return _query;
      }
    };
  }

  @Override
  public Object upsertMessage(final MessageEntity entity,
      final Continuation<? super Unit> $completion) {
    return CoroutinesRoom.execute(__db, true, new Callable<Unit>() {
      @Override
      @NonNull
      public Unit call() throws Exception {
        __db.beginTransaction();
        try {
          __insertionAdapterOfMessageEntity.insert(entity);
          __db.setTransactionSuccessful();
          return Unit.INSTANCE;
        } finally {
          __db.endTransaction();
        }
      }
    }, $completion);
  }

  @Override
  public Object upsertMessages(final List<MessageEntity> entities,
      final Continuation<? super Unit> $completion) {
    return CoroutinesRoom.execute(__db, true, new Callable<Unit>() {
      @Override
      @NonNull
      public Unit call() throws Exception {
        __db.beginTransaction();
        try {
          __insertionAdapterOfMessageEntity.insert(entities);
          __db.setTransactionSuccessful();
          return Unit.INSTANCE;
        } finally {
          __db.endTransaction();
        }
      }
    }, $completion);
  }

  @Override
  public Object insertEndorsement(final EndorsementEntity entity,
      final Continuation<? super Long> $completion) {
    return CoroutinesRoom.execute(__db, true, new Callable<Long>() {
      @Override
      @NonNull
      public Long call() throws Exception {
        __db.beginTransaction();
        try {
          final Long _result = __insertionAdapterOfEndorsementEntity.insertAndReturnId(entity);
          __db.setTransactionSuccessful();
          return _result;
        } finally {
          __db.endTransaction();
        }
      }
    }, $completion);
  }

  @Override
  public Object upsertPeer(final PeerEntity peer, final Continuation<? super Unit> $completion) {
    return CoroutinesRoom.execute(__db, true, new Callable<Unit>() {
      @Override
      @NonNull
      public Unit call() throws Exception {
        __db.beginTransaction();
        try {
          __insertionAdapterOfPeerEntity.insert(peer);
          __db.setTransactionSuccessful();
          return Unit.INSTANCE;
        } finally {
          __db.endTransaction();
        }
      }
    }, $completion);
  }

  @Override
  public Object upsertPeerStats(final PeerStatsEntity stats,
      final Continuation<? super Unit> $completion) {
    return CoroutinesRoom.execute(__db, true, new Callable<Unit>() {
      @Override
      @NonNull
      public Unit call() throws Exception {
        __db.beginTransaction();
        try {
          __insertionAdapterOfPeerStatsEntity.insert(stats);
          __db.setTransactionSuccessful();
          return Unit.INSTANCE;
        } finally {
          __db.endTransaction();
        }
      }
    }, $completion);
  }

  @Override
  public Object updateMessageStatus(final String id, final ConfidenceLevel confidence,
      final int endorsements, final boolean responderVerified, final double priorityScore,
      final Continuation<? super Unit> $completion) {
    return CoroutinesRoom.execute(__db, true, new Callable<Unit>() {
      @Override
      @NonNull
      public Unit call() throws Exception {
        final SupportSQLiteStatement _stmt = __preparedStmtOfUpdateMessageStatus.acquire();
        int _argIndex = 1;
        final String _tmp = __meshTypeConverters.fromConfidenceLevel(confidence);
        _stmt.bindString(_argIndex, _tmp);
        _argIndex = 2;
        _stmt.bindLong(_argIndex, endorsements);
        _argIndex = 3;
        final int _tmp_1 = responderVerified ? 1 : 0;
        _stmt.bindLong(_argIndex, _tmp_1);
        _argIndex = 4;
        _stmt.bindDouble(_argIndex, priorityScore);
        _argIndex = 5;
        _stmt.bindString(_argIndex, id);
        try {
          __db.beginTransaction();
          try {
            _stmt.executeUpdateDelete();
            __db.setTransactionSuccessful();
            return Unit.INSTANCE;
          } finally {
            __db.endTransaction();
          }
        } finally {
          __preparedStmtOfUpdateMessageStatus.release(_stmt);
        }
      }
    }, $completion);
  }

  @Override
  public Object expireOldMessages(final long nowMs, final MessageType sosType,
      final Continuation<? super Integer> $completion) {
    return CoroutinesRoom.execute(__db, true, new Callable<Integer>() {
      @Override
      @NonNull
      public Integer call() throws Exception {
        final SupportSQLiteStatement _stmt = __preparedStmtOfExpireOldMessages.acquire();
        int _argIndex = 1;
        _stmt.bindLong(_argIndex, nowMs);
        _argIndex = 2;
        final String _tmp = __meshTypeConverters.fromMessageType(sosType);
        _stmt.bindString(_argIndex, _tmp);
        try {
          __db.beginTransaction();
          try {
            final Integer _result = _stmt.executeUpdateDelete();
            __db.setTransactionSuccessful();
            return _result;
          } finally {
            __db.endTransaction();
          }
        } finally {
          __preparedStmtOfExpireOldMessages.release(_stmt);
        }
      }
    }, $completion);
  }

  @Override
  public Object clearAllMessages(final Continuation<? super Unit> $completion) {
    return CoroutinesRoom.execute(__db, true, new Callable<Unit>() {
      @Override
      @NonNull
      public Unit call() throws Exception {
        final SupportSQLiteStatement _stmt = __preparedStmtOfClearAllMessages.acquire();
        try {
          __db.beginTransaction();
          try {
            _stmt.executeUpdateDelete();
            __db.setTransactionSuccessful();
            return Unit.INSTANCE;
          } finally {
            __db.endTransaction();
          }
        } finally {
          __preparedStmtOfClearAllMessages.release(_stmt);
        }
      }
    }, $completion);
  }

  @Override
  public Object clearAllEndorsements(final Continuation<? super Unit> $completion) {
    return CoroutinesRoom.execute(__db, true, new Callable<Unit>() {
      @Override
      @NonNull
      public Unit call() throws Exception {
        final SupportSQLiteStatement _stmt = __preparedStmtOfClearAllEndorsements.acquire();
        try {
          __db.beginTransaction();
          try {
            _stmt.executeUpdateDelete();
            __db.setTransactionSuccessful();
            return Unit.INSTANCE;
          } finally {
            __db.endTransaction();
          }
        } finally {
          __preparedStmtOfClearAllEndorsements.release(_stmt);
        }
      }
    }, $completion);
  }

  @Override
  public Object markAllPeersDisconnected(final Continuation<? super Unit> $completion) {
    return CoroutinesRoom.execute(__db, true, new Callable<Unit>() {
      @Override
      @NonNull
      public Unit call() throws Exception {
        final SupportSQLiteStatement _stmt = __preparedStmtOfMarkAllPeersDisconnected.acquire();
        try {
          __db.beginTransaction();
          try {
            _stmt.executeUpdateDelete();
            __db.setTransactionSuccessful();
            return Unit.INSTANCE;
          } finally {
            __db.endTransaction();
          }
        } finally {
          __preparedStmtOfMarkAllPeersDisconnected.release(_stmt);
        }
      }
    }, $completion);
  }

  @Override
  public Flow<List<MessageEntity>> observeAllMessages() {
    final String _sql = "SELECT * FROM messages ORDER BY priorityScore DESC, createdAt DESC, id ASC";
    final RoomSQLiteQuery _statement = RoomSQLiteQuery.acquire(_sql, 0);
    return CoroutinesRoom.createFlow(__db, false, new String[] {"messages"}, new Callable<List<MessageEntity>>() {
      @Override
      @NonNull
      public List<MessageEntity> call() throws Exception {
        final Cursor _cursor = DBUtil.query(__db, _statement, false, null);
        try {
          final int _cursorIndexOfId = CursorUtil.getColumnIndexOrThrow(_cursor, "id");
          final int _cursorIndexOfType = CursorUtil.getColumnIndexOrThrow(_cursor, "type");
          final int _cursorIndexOfPayloadJson = CursorUtil.getColumnIndexOrThrow(_cursor, "payloadJson");
          final int _cursorIndexOfLat = CursorUtil.getColumnIndexOrThrow(_cursor, "lat");
          final int _cursorIndexOfLon = CursorUtil.getColumnIndexOrThrow(_cursor, "lon");
          final int _cursorIndexOfCreatedAt = CursorUtil.getColumnIndexOrThrow(_cursor, "createdAt");
          final int _cursorIndexOfTtl = CursorUtil.getColumnIndexOrThrow(_cursor, "ttl");
          final int _cursorIndexOfHopCount = CursorUtil.getColumnIndexOrThrow(_cursor, "hopCount");
          final int _cursorIndexOfSenderPubKey = CursorUtil.getColumnIndexOrThrow(_cursor, "senderPubKey");
          final int _cursorIndexOfSignature = CursorUtil.getColumnIndexOrThrow(_cursor, "signature");
          final int _cursorIndexOfConfidenceLevel = CursorUtil.getColumnIndexOrThrow(_cursor, "confidenceLevel");
          final int _cursorIndexOfEndorsementCount = CursorUtil.getColumnIndexOrThrow(_cursor, "endorsementCount");
          final int _cursorIndexOfResponderVerified = CursorUtil.getColumnIndexOrThrow(_cursor, "responderVerified");
          final int _cursorIndexOfPriorityScore = CursorUtil.getColumnIndexOrThrow(_cursor, "priorityScore");
          final int _cursorIndexOfHopPath = CursorUtil.getColumnIndexOrThrow(_cursor, "hopPath");
          final int _cursorIndexOfReceivedAt = CursorUtil.getColumnIndexOrThrow(_cursor, "receivedAt");
          final int _cursorIndexOfLastReceivedFromPeerId = CursorUtil.getColumnIndexOrThrow(_cursor, "lastReceivedFromPeerId");
          final int _cursorIndexOfExpiresAt = CursorUtil.getColumnIndexOrThrow(_cursor, "expiresAt");
          final List<MessageEntity> _result = new ArrayList<MessageEntity>(_cursor.getCount());
          while (_cursor.moveToNext()) {
            final MessageEntity _item;
            final String _tmpId;
            _tmpId = _cursor.getString(_cursorIndexOfId);
            final MessageType _tmpType;
            final String _tmp;
            _tmp = _cursor.getString(_cursorIndexOfType);
            _tmpType = __meshTypeConverters.toMessageType(_tmp);
            final String _tmpPayloadJson;
            _tmpPayloadJson = _cursor.getString(_cursorIndexOfPayloadJson);
            final double _tmpLat;
            _tmpLat = _cursor.getDouble(_cursorIndexOfLat);
            final double _tmpLon;
            _tmpLon = _cursor.getDouble(_cursorIndexOfLon);
            final long _tmpCreatedAt;
            _tmpCreatedAt = _cursor.getLong(_cursorIndexOfCreatedAt);
            final int _tmpTtl;
            _tmpTtl = _cursor.getInt(_cursorIndexOfTtl);
            final int _tmpHopCount;
            _tmpHopCount = _cursor.getInt(_cursorIndexOfHopCount);
            final String _tmpSenderPubKey;
            _tmpSenderPubKey = _cursor.getString(_cursorIndexOfSenderPubKey);
            final String _tmpSignature;
            _tmpSignature = _cursor.getString(_cursorIndexOfSignature);
            final ConfidenceLevel _tmpConfidenceLevel;
            final String _tmp_1;
            _tmp_1 = _cursor.getString(_cursorIndexOfConfidenceLevel);
            _tmpConfidenceLevel = __meshTypeConverters.toConfidenceLevel(_tmp_1);
            final int _tmpEndorsementCount;
            _tmpEndorsementCount = _cursor.getInt(_cursorIndexOfEndorsementCount);
            final boolean _tmpResponderVerified;
            final int _tmp_2;
            _tmp_2 = _cursor.getInt(_cursorIndexOfResponderVerified);
            _tmpResponderVerified = _tmp_2 != 0;
            final double _tmpPriorityScore;
            _tmpPriorityScore = _cursor.getDouble(_cursorIndexOfPriorityScore);
            final String _tmpHopPath;
            _tmpHopPath = _cursor.getString(_cursorIndexOfHopPath);
            final long _tmpReceivedAt;
            _tmpReceivedAt = _cursor.getLong(_cursorIndexOfReceivedAt);
            final String _tmpLastReceivedFromPeerId;
            if (_cursor.isNull(_cursorIndexOfLastReceivedFromPeerId)) {
              _tmpLastReceivedFromPeerId = null;
            } else {
              _tmpLastReceivedFromPeerId = _cursor.getString(_cursorIndexOfLastReceivedFromPeerId);
            }
            final long _tmpExpiresAt;
            _tmpExpiresAt = _cursor.getLong(_cursorIndexOfExpiresAt);
            _item = new MessageEntity(_tmpId,_tmpType,_tmpPayloadJson,_tmpLat,_tmpLon,_tmpCreatedAt,_tmpTtl,_tmpHopCount,_tmpSenderPubKey,_tmpSignature,_tmpConfidenceLevel,_tmpEndorsementCount,_tmpResponderVerified,_tmpPriorityScore,_tmpHopPath,_tmpReceivedAt,_tmpLastReceivedFromPeerId,_tmpExpiresAt);
            _result.add(_item);
          }
          return _result;
        } finally {
          _cursor.close();
        }
      }

      @Override
      protected void finalize() {
        _statement.release();
      }
    });
  }

  @Override
  public Object getAllMessages(final Continuation<? super List<MessageEntity>> $completion) {
    final String _sql = "SELECT * FROM messages ORDER BY priorityScore DESC, createdAt DESC, id ASC";
    final RoomSQLiteQuery _statement = RoomSQLiteQuery.acquire(_sql, 0);
    final CancellationSignal _cancellationSignal = DBUtil.createCancellationSignal();
    return CoroutinesRoom.execute(__db, false, _cancellationSignal, new Callable<List<MessageEntity>>() {
      @Override
      @NonNull
      public List<MessageEntity> call() throws Exception {
        final Cursor _cursor = DBUtil.query(__db, _statement, false, null);
        try {
          final int _cursorIndexOfId = CursorUtil.getColumnIndexOrThrow(_cursor, "id");
          final int _cursorIndexOfType = CursorUtil.getColumnIndexOrThrow(_cursor, "type");
          final int _cursorIndexOfPayloadJson = CursorUtil.getColumnIndexOrThrow(_cursor, "payloadJson");
          final int _cursorIndexOfLat = CursorUtil.getColumnIndexOrThrow(_cursor, "lat");
          final int _cursorIndexOfLon = CursorUtil.getColumnIndexOrThrow(_cursor, "lon");
          final int _cursorIndexOfCreatedAt = CursorUtil.getColumnIndexOrThrow(_cursor, "createdAt");
          final int _cursorIndexOfTtl = CursorUtil.getColumnIndexOrThrow(_cursor, "ttl");
          final int _cursorIndexOfHopCount = CursorUtil.getColumnIndexOrThrow(_cursor, "hopCount");
          final int _cursorIndexOfSenderPubKey = CursorUtil.getColumnIndexOrThrow(_cursor, "senderPubKey");
          final int _cursorIndexOfSignature = CursorUtil.getColumnIndexOrThrow(_cursor, "signature");
          final int _cursorIndexOfConfidenceLevel = CursorUtil.getColumnIndexOrThrow(_cursor, "confidenceLevel");
          final int _cursorIndexOfEndorsementCount = CursorUtil.getColumnIndexOrThrow(_cursor, "endorsementCount");
          final int _cursorIndexOfResponderVerified = CursorUtil.getColumnIndexOrThrow(_cursor, "responderVerified");
          final int _cursorIndexOfPriorityScore = CursorUtil.getColumnIndexOrThrow(_cursor, "priorityScore");
          final int _cursorIndexOfHopPath = CursorUtil.getColumnIndexOrThrow(_cursor, "hopPath");
          final int _cursorIndexOfReceivedAt = CursorUtil.getColumnIndexOrThrow(_cursor, "receivedAt");
          final int _cursorIndexOfLastReceivedFromPeerId = CursorUtil.getColumnIndexOrThrow(_cursor, "lastReceivedFromPeerId");
          final int _cursorIndexOfExpiresAt = CursorUtil.getColumnIndexOrThrow(_cursor, "expiresAt");
          final List<MessageEntity> _result = new ArrayList<MessageEntity>(_cursor.getCount());
          while (_cursor.moveToNext()) {
            final MessageEntity _item;
            final String _tmpId;
            _tmpId = _cursor.getString(_cursorIndexOfId);
            final MessageType _tmpType;
            final String _tmp;
            _tmp = _cursor.getString(_cursorIndexOfType);
            _tmpType = __meshTypeConverters.toMessageType(_tmp);
            final String _tmpPayloadJson;
            _tmpPayloadJson = _cursor.getString(_cursorIndexOfPayloadJson);
            final double _tmpLat;
            _tmpLat = _cursor.getDouble(_cursorIndexOfLat);
            final double _tmpLon;
            _tmpLon = _cursor.getDouble(_cursorIndexOfLon);
            final long _tmpCreatedAt;
            _tmpCreatedAt = _cursor.getLong(_cursorIndexOfCreatedAt);
            final int _tmpTtl;
            _tmpTtl = _cursor.getInt(_cursorIndexOfTtl);
            final int _tmpHopCount;
            _tmpHopCount = _cursor.getInt(_cursorIndexOfHopCount);
            final String _tmpSenderPubKey;
            _tmpSenderPubKey = _cursor.getString(_cursorIndexOfSenderPubKey);
            final String _tmpSignature;
            _tmpSignature = _cursor.getString(_cursorIndexOfSignature);
            final ConfidenceLevel _tmpConfidenceLevel;
            final String _tmp_1;
            _tmp_1 = _cursor.getString(_cursorIndexOfConfidenceLevel);
            _tmpConfidenceLevel = __meshTypeConverters.toConfidenceLevel(_tmp_1);
            final int _tmpEndorsementCount;
            _tmpEndorsementCount = _cursor.getInt(_cursorIndexOfEndorsementCount);
            final boolean _tmpResponderVerified;
            final int _tmp_2;
            _tmp_2 = _cursor.getInt(_cursorIndexOfResponderVerified);
            _tmpResponderVerified = _tmp_2 != 0;
            final double _tmpPriorityScore;
            _tmpPriorityScore = _cursor.getDouble(_cursorIndexOfPriorityScore);
            final String _tmpHopPath;
            _tmpHopPath = _cursor.getString(_cursorIndexOfHopPath);
            final long _tmpReceivedAt;
            _tmpReceivedAt = _cursor.getLong(_cursorIndexOfReceivedAt);
            final String _tmpLastReceivedFromPeerId;
            if (_cursor.isNull(_cursorIndexOfLastReceivedFromPeerId)) {
              _tmpLastReceivedFromPeerId = null;
            } else {
              _tmpLastReceivedFromPeerId = _cursor.getString(_cursorIndexOfLastReceivedFromPeerId);
            }
            final long _tmpExpiresAt;
            _tmpExpiresAt = _cursor.getLong(_cursorIndexOfExpiresAt);
            _item = new MessageEntity(_tmpId,_tmpType,_tmpPayloadJson,_tmpLat,_tmpLon,_tmpCreatedAt,_tmpTtl,_tmpHopCount,_tmpSenderPubKey,_tmpSignature,_tmpConfidenceLevel,_tmpEndorsementCount,_tmpResponderVerified,_tmpPriorityScore,_tmpHopPath,_tmpReceivedAt,_tmpLastReceivedFromPeerId,_tmpExpiresAt);
            _result.add(_item);
          }
          return _result;
        } finally {
          _cursor.close();
          _statement.release();
        }
      }
    }, $completion);
  }

  @Override
  public Object getAllIds(final Continuation<? super List<String>> $completion) {
    final String _sql = "SELECT id FROM messages";
    final RoomSQLiteQuery _statement = RoomSQLiteQuery.acquire(_sql, 0);
    final CancellationSignal _cancellationSignal = DBUtil.createCancellationSignal();
    return CoroutinesRoom.execute(__db, false, _cancellationSignal, new Callable<List<String>>() {
      @Override
      @NonNull
      public List<String> call() throws Exception {
        final Cursor _cursor = DBUtil.query(__db, _statement, false, null);
        try {
          final List<String> _result = new ArrayList<String>(_cursor.getCount());
          while (_cursor.moveToNext()) {
            final String _item;
            _item = _cursor.getString(0);
            _result.add(_item);
          }
          return _result;
        } finally {
          _cursor.close();
          _statement.release();
        }
      }
    }, $completion);
  }

  @Override
  public Object getSummaryVector(final Continuation<? super List<SummaryVectorEntry>> $completion) {
    final String _sql = "SELECT id, priorityScore, endorsementCount, responderVerified FROM messages ORDER BY priorityScore DESC, createdAt DESC";
    final RoomSQLiteQuery _statement = RoomSQLiteQuery.acquire(_sql, 0);
    final CancellationSignal _cancellationSignal = DBUtil.createCancellationSignal();
    return CoroutinesRoom.execute(__db, false, _cancellationSignal, new Callable<List<SummaryVectorEntry>>() {
      @Override
      @NonNull
      public List<SummaryVectorEntry> call() throws Exception {
        final Cursor _cursor = DBUtil.query(__db, _statement, false, null);
        try {
          final int _cursorIndexOfId = 0;
          final int _cursorIndexOfPriorityScore = 1;
          final int _cursorIndexOfEndorsementCount = 2;
          final int _cursorIndexOfResponderVerified = 3;
          final List<SummaryVectorEntry> _result = new ArrayList<SummaryVectorEntry>(_cursor.getCount());
          while (_cursor.moveToNext()) {
            final SummaryVectorEntry _item;
            final String _tmpId;
            _tmpId = _cursor.getString(_cursorIndexOfId);
            final double _tmpPriorityScore;
            _tmpPriorityScore = _cursor.getDouble(_cursorIndexOfPriorityScore);
            final int _tmpEndorsementCount;
            _tmpEndorsementCount = _cursor.getInt(_cursorIndexOfEndorsementCount);
            final boolean _tmpResponderVerified;
            final int _tmp;
            _tmp = _cursor.getInt(_cursorIndexOfResponderVerified);
            _tmpResponderVerified = _tmp != 0;
            _item = new SummaryVectorEntry(_tmpId,_tmpPriorityScore,_tmpEndorsementCount,_tmpResponderVerified);
            _result.add(_item);
          }
          return _result;
        } finally {
          _cursor.close();
          _statement.release();
        }
      }
    }, $completion);
  }

  @Override
  public Object getMessagesByIds(final List<String> ids,
      final Continuation<? super List<MessageEntity>> $completion) {
    final StringBuilder _stringBuilder = StringUtil.newStringBuilder();
    _stringBuilder.append("SELECT * FROM messages WHERE id IN (");
    final int _inputSize = ids.size();
    StringUtil.appendPlaceholders(_stringBuilder, _inputSize);
    _stringBuilder.append(")");
    final String _sql = _stringBuilder.toString();
    final int _argCount = 0 + _inputSize;
    final RoomSQLiteQuery _statement = RoomSQLiteQuery.acquire(_sql, _argCount);
    int _argIndex = 1;
    for (String _item : ids) {
      _statement.bindString(_argIndex, _item);
      _argIndex++;
    }
    final CancellationSignal _cancellationSignal = DBUtil.createCancellationSignal();
    return CoroutinesRoom.execute(__db, false, _cancellationSignal, new Callable<List<MessageEntity>>() {
      @Override
      @NonNull
      public List<MessageEntity> call() throws Exception {
        final Cursor _cursor = DBUtil.query(__db, _statement, false, null);
        try {
          final int _cursorIndexOfId = CursorUtil.getColumnIndexOrThrow(_cursor, "id");
          final int _cursorIndexOfType = CursorUtil.getColumnIndexOrThrow(_cursor, "type");
          final int _cursorIndexOfPayloadJson = CursorUtil.getColumnIndexOrThrow(_cursor, "payloadJson");
          final int _cursorIndexOfLat = CursorUtil.getColumnIndexOrThrow(_cursor, "lat");
          final int _cursorIndexOfLon = CursorUtil.getColumnIndexOrThrow(_cursor, "lon");
          final int _cursorIndexOfCreatedAt = CursorUtil.getColumnIndexOrThrow(_cursor, "createdAt");
          final int _cursorIndexOfTtl = CursorUtil.getColumnIndexOrThrow(_cursor, "ttl");
          final int _cursorIndexOfHopCount = CursorUtil.getColumnIndexOrThrow(_cursor, "hopCount");
          final int _cursorIndexOfSenderPubKey = CursorUtil.getColumnIndexOrThrow(_cursor, "senderPubKey");
          final int _cursorIndexOfSignature = CursorUtil.getColumnIndexOrThrow(_cursor, "signature");
          final int _cursorIndexOfConfidenceLevel = CursorUtil.getColumnIndexOrThrow(_cursor, "confidenceLevel");
          final int _cursorIndexOfEndorsementCount = CursorUtil.getColumnIndexOrThrow(_cursor, "endorsementCount");
          final int _cursorIndexOfResponderVerified = CursorUtil.getColumnIndexOrThrow(_cursor, "responderVerified");
          final int _cursorIndexOfPriorityScore = CursorUtil.getColumnIndexOrThrow(_cursor, "priorityScore");
          final int _cursorIndexOfHopPath = CursorUtil.getColumnIndexOrThrow(_cursor, "hopPath");
          final int _cursorIndexOfReceivedAt = CursorUtil.getColumnIndexOrThrow(_cursor, "receivedAt");
          final int _cursorIndexOfLastReceivedFromPeerId = CursorUtil.getColumnIndexOrThrow(_cursor, "lastReceivedFromPeerId");
          final int _cursorIndexOfExpiresAt = CursorUtil.getColumnIndexOrThrow(_cursor, "expiresAt");
          final List<MessageEntity> _result = new ArrayList<MessageEntity>(_cursor.getCount());
          while (_cursor.moveToNext()) {
            final MessageEntity _item_1;
            final String _tmpId;
            _tmpId = _cursor.getString(_cursorIndexOfId);
            final MessageType _tmpType;
            final String _tmp;
            _tmp = _cursor.getString(_cursorIndexOfType);
            _tmpType = __meshTypeConverters.toMessageType(_tmp);
            final String _tmpPayloadJson;
            _tmpPayloadJson = _cursor.getString(_cursorIndexOfPayloadJson);
            final double _tmpLat;
            _tmpLat = _cursor.getDouble(_cursorIndexOfLat);
            final double _tmpLon;
            _tmpLon = _cursor.getDouble(_cursorIndexOfLon);
            final long _tmpCreatedAt;
            _tmpCreatedAt = _cursor.getLong(_cursorIndexOfCreatedAt);
            final int _tmpTtl;
            _tmpTtl = _cursor.getInt(_cursorIndexOfTtl);
            final int _tmpHopCount;
            _tmpHopCount = _cursor.getInt(_cursorIndexOfHopCount);
            final String _tmpSenderPubKey;
            _tmpSenderPubKey = _cursor.getString(_cursorIndexOfSenderPubKey);
            final String _tmpSignature;
            _tmpSignature = _cursor.getString(_cursorIndexOfSignature);
            final ConfidenceLevel _tmpConfidenceLevel;
            final String _tmp_1;
            _tmp_1 = _cursor.getString(_cursorIndexOfConfidenceLevel);
            _tmpConfidenceLevel = __meshTypeConverters.toConfidenceLevel(_tmp_1);
            final int _tmpEndorsementCount;
            _tmpEndorsementCount = _cursor.getInt(_cursorIndexOfEndorsementCount);
            final boolean _tmpResponderVerified;
            final int _tmp_2;
            _tmp_2 = _cursor.getInt(_cursorIndexOfResponderVerified);
            _tmpResponderVerified = _tmp_2 != 0;
            final double _tmpPriorityScore;
            _tmpPriorityScore = _cursor.getDouble(_cursorIndexOfPriorityScore);
            final String _tmpHopPath;
            _tmpHopPath = _cursor.getString(_cursorIndexOfHopPath);
            final long _tmpReceivedAt;
            _tmpReceivedAt = _cursor.getLong(_cursorIndexOfReceivedAt);
            final String _tmpLastReceivedFromPeerId;
            if (_cursor.isNull(_cursorIndexOfLastReceivedFromPeerId)) {
              _tmpLastReceivedFromPeerId = null;
            } else {
              _tmpLastReceivedFromPeerId = _cursor.getString(_cursorIndexOfLastReceivedFromPeerId);
            }
            final long _tmpExpiresAt;
            _tmpExpiresAt = _cursor.getLong(_cursorIndexOfExpiresAt);
            _item_1 = new MessageEntity(_tmpId,_tmpType,_tmpPayloadJson,_tmpLat,_tmpLon,_tmpCreatedAt,_tmpTtl,_tmpHopCount,_tmpSenderPubKey,_tmpSignature,_tmpConfidenceLevel,_tmpEndorsementCount,_tmpResponderVerified,_tmpPriorityScore,_tmpHopPath,_tmpReceivedAt,_tmpLastReceivedFromPeerId,_tmpExpiresAt);
            _result.add(_item_1);
          }
          return _result;
        } finally {
          _cursor.close();
          _statement.release();
        }
      }
    }, $completion);
  }

  @Override
  public Object getMessageById(final String id,
      final Continuation<? super MessageEntity> $completion) {
    final String _sql = "SELECT * FROM messages WHERE id = ? LIMIT 1";
    final RoomSQLiteQuery _statement = RoomSQLiteQuery.acquire(_sql, 1);
    int _argIndex = 1;
    _statement.bindString(_argIndex, id);
    final CancellationSignal _cancellationSignal = DBUtil.createCancellationSignal();
    return CoroutinesRoom.execute(__db, false, _cancellationSignal, new Callable<MessageEntity>() {
      @Override
      @Nullable
      public MessageEntity call() throws Exception {
        final Cursor _cursor = DBUtil.query(__db, _statement, false, null);
        try {
          final int _cursorIndexOfId = CursorUtil.getColumnIndexOrThrow(_cursor, "id");
          final int _cursorIndexOfType = CursorUtil.getColumnIndexOrThrow(_cursor, "type");
          final int _cursorIndexOfPayloadJson = CursorUtil.getColumnIndexOrThrow(_cursor, "payloadJson");
          final int _cursorIndexOfLat = CursorUtil.getColumnIndexOrThrow(_cursor, "lat");
          final int _cursorIndexOfLon = CursorUtil.getColumnIndexOrThrow(_cursor, "lon");
          final int _cursorIndexOfCreatedAt = CursorUtil.getColumnIndexOrThrow(_cursor, "createdAt");
          final int _cursorIndexOfTtl = CursorUtil.getColumnIndexOrThrow(_cursor, "ttl");
          final int _cursorIndexOfHopCount = CursorUtil.getColumnIndexOrThrow(_cursor, "hopCount");
          final int _cursorIndexOfSenderPubKey = CursorUtil.getColumnIndexOrThrow(_cursor, "senderPubKey");
          final int _cursorIndexOfSignature = CursorUtil.getColumnIndexOrThrow(_cursor, "signature");
          final int _cursorIndexOfConfidenceLevel = CursorUtil.getColumnIndexOrThrow(_cursor, "confidenceLevel");
          final int _cursorIndexOfEndorsementCount = CursorUtil.getColumnIndexOrThrow(_cursor, "endorsementCount");
          final int _cursorIndexOfResponderVerified = CursorUtil.getColumnIndexOrThrow(_cursor, "responderVerified");
          final int _cursorIndexOfPriorityScore = CursorUtil.getColumnIndexOrThrow(_cursor, "priorityScore");
          final int _cursorIndexOfHopPath = CursorUtil.getColumnIndexOrThrow(_cursor, "hopPath");
          final int _cursorIndexOfReceivedAt = CursorUtil.getColumnIndexOrThrow(_cursor, "receivedAt");
          final int _cursorIndexOfLastReceivedFromPeerId = CursorUtil.getColumnIndexOrThrow(_cursor, "lastReceivedFromPeerId");
          final int _cursorIndexOfExpiresAt = CursorUtil.getColumnIndexOrThrow(_cursor, "expiresAt");
          final MessageEntity _result;
          if (_cursor.moveToFirst()) {
            final String _tmpId;
            _tmpId = _cursor.getString(_cursorIndexOfId);
            final MessageType _tmpType;
            final String _tmp;
            _tmp = _cursor.getString(_cursorIndexOfType);
            _tmpType = __meshTypeConverters.toMessageType(_tmp);
            final String _tmpPayloadJson;
            _tmpPayloadJson = _cursor.getString(_cursorIndexOfPayloadJson);
            final double _tmpLat;
            _tmpLat = _cursor.getDouble(_cursorIndexOfLat);
            final double _tmpLon;
            _tmpLon = _cursor.getDouble(_cursorIndexOfLon);
            final long _tmpCreatedAt;
            _tmpCreatedAt = _cursor.getLong(_cursorIndexOfCreatedAt);
            final int _tmpTtl;
            _tmpTtl = _cursor.getInt(_cursorIndexOfTtl);
            final int _tmpHopCount;
            _tmpHopCount = _cursor.getInt(_cursorIndexOfHopCount);
            final String _tmpSenderPubKey;
            _tmpSenderPubKey = _cursor.getString(_cursorIndexOfSenderPubKey);
            final String _tmpSignature;
            _tmpSignature = _cursor.getString(_cursorIndexOfSignature);
            final ConfidenceLevel _tmpConfidenceLevel;
            final String _tmp_1;
            _tmp_1 = _cursor.getString(_cursorIndexOfConfidenceLevel);
            _tmpConfidenceLevel = __meshTypeConverters.toConfidenceLevel(_tmp_1);
            final int _tmpEndorsementCount;
            _tmpEndorsementCount = _cursor.getInt(_cursorIndexOfEndorsementCount);
            final boolean _tmpResponderVerified;
            final int _tmp_2;
            _tmp_2 = _cursor.getInt(_cursorIndexOfResponderVerified);
            _tmpResponderVerified = _tmp_2 != 0;
            final double _tmpPriorityScore;
            _tmpPriorityScore = _cursor.getDouble(_cursorIndexOfPriorityScore);
            final String _tmpHopPath;
            _tmpHopPath = _cursor.getString(_cursorIndexOfHopPath);
            final long _tmpReceivedAt;
            _tmpReceivedAt = _cursor.getLong(_cursorIndexOfReceivedAt);
            final String _tmpLastReceivedFromPeerId;
            if (_cursor.isNull(_cursorIndexOfLastReceivedFromPeerId)) {
              _tmpLastReceivedFromPeerId = null;
            } else {
              _tmpLastReceivedFromPeerId = _cursor.getString(_cursorIndexOfLastReceivedFromPeerId);
            }
            final long _tmpExpiresAt;
            _tmpExpiresAt = _cursor.getLong(_cursorIndexOfExpiresAt);
            _result = new MessageEntity(_tmpId,_tmpType,_tmpPayloadJson,_tmpLat,_tmpLon,_tmpCreatedAt,_tmpTtl,_tmpHopCount,_tmpSenderPubKey,_tmpSignature,_tmpConfidenceLevel,_tmpEndorsementCount,_tmpResponderVerified,_tmpPriorityScore,_tmpHopPath,_tmpReceivedAt,_tmpLastReceivedFromPeerId,_tmpExpiresAt);
          } else {
            _result = null;
          }
          return _result;
        } finally {
          _cursor.close();
          _statement.release();
        }
      }
    }, $completion);
  }

  @Override
  public Object getTopNByPriority(final int limit,
      final Continuation<? super List<MessageEntity>> $completion) {
    final String _sql = "SELECT * FROM messages ORDER BY priorityScore DESC, createdAt DESC, id ASC LIMIT ?";
    final RoomSQLiteQuery _statement = RoomSQLiteQuery.acquire(_sql, 1);
    int _argIndex = 1;
    _statement.bindLong(_argIndex, limit);
    final CancellationSignal _cancellationSignal = DBUtil.createCancellationSignal();
    return CoroutinesRoom.execute(__db, false, _cancellationSignal, new Callable<List<MessageEntity>>() {
      @Override
      @NonNull
      public List<MessageEntity> call() throws Exception {
        final Cursor _cursor = DBUtil.query(__db, _statement, false, null);
        try {
          final int _cursorIndexOfId = CursorUtil.getColumnIndexOrThrow(_cursor, "id");
          final int _cursorIndexOfType = CursorUtil.getColumnIndexOrThrow(_cursor, "type");
          final int _cursorIndexOfPayloadJson = CursorUtil.getColumnIndexOrThrow(_cursor, "payloadJson");
          final int _cursorIndexOfLat = CursorUtil.getColumnIndexOrThrow(_cursor, "lat");
          final int _cursorIndexOfLon = CursorUtil.getColumnIndexOrThrow(_cursor, "lon");
          final int _cursorIndexOfCreatedAt = CursorUtil.getColumnIndexOrThrow(_cursor, "createdAt");
          final int _cursorIndexOfTtl = CursorUtil.getColumnIndexOrThrow(_cursor, "ttl");
          final int _cursorIndexOfHopCount = CursorUtil.getColumnIndexOrThrow(_cursor, "hopCount");
          final int _cursorIndexOfSenderPubKey = CursorUtil.getColumnIndexOrThrow(_cursor, "senderPubKey");
          final int _cursorIndexOfSignature = CursorUtil.getColumnIndexOrThrow(_cursor, "signature");
          final int _cursorIndexOfConfidenceLevel = CursorUtil.getColumnIndexOrThrow(_cursor, "confidenceLevel");
          final int _cursorIndexOfEndorsementCount = CursorUtil.getColumnIndexOrThrow(_cursor, "endorsementCount");
          final int _cursorIndexOfResponderVerified = CursorUtil.getColumnIndexOrThrow(_cursor, "responderVerified");
          final int _cursorIndexOfPriorityScore = CursorUtil.getColumnIndexOrThrow(_cursor, "priorityScore");
          final int _cursorIndexOfHopPath = CursorUtil.getColumnIndexOrThrow(_cursor, "hopPath");
          final int _cursorIndexOfReceivedAt = CursorUtil.getColumnIndexOrThrow(_cursor, "receivedAt");
          final int _cursorIndexOfLastReceivedFromPeerId = CursorUtil.getColumnIndexOrThrow(_cursor, "lastReceivedFromPeerId");
          final int _cursorIndexOfExpiresAt = CursorUtil.getColumnIndexOrThrow(_cursor, "expiresAt");
          final List<MessageEntity> _result = new ArrayList<MessageEntity>(_cursor.getCount());
          while (_cursor.moveToNext()) {
            final MessageEntity _item;
            final String _tmpId;
            _tmpId = _cursor.getString(_cursorIndexOfId);
            final MessageType _tmpType;
            final String _tmp;
            _tmp = _cursor.getString(_cursorIndexOfType);
            _tmpType = __meshTypeConverters.toMessageType(_tmp);
            final String _tmpPayloadJson;
            _tmpPayloadJson = _cursor.getString(_cursorIndexOfPayloadJson);
            final double _tmpLat;
            _tmpLat = _cursor.getDouble(_cursorIndexOfLat);
            final double _tmpLon;
            _tmpLon = _cursor.getDouble(_cursorIndexOfLon);
            final long _tmpCreatedAt;
            _tmpCreatedAt = _cursor.getLong(_cursorIndexOfCreatedAt);
            final int _tmpTtl;
            _tmpTtl = _cursor.getInt(_cursorIndexOfTtl);
            final int _tmpHopCount;
            _tmpHopCount = _cursor.getInt(_cursorIndexOfHopCount);
            final String _tmpSenderPubKey;
            _tmpSenderPubKey = _cursor.getString(_cursorIndexOfSenderPubKey);
            final String _tmpSignature;
            _tmpSignature = _cursor.getString(_cursorIndexOfSignature);
            final ConfidenceLevel _tmpConfidenceLevel;
            final String _tmp_1;
            _tmp_1 = _cursor.getString(_cursorIndexOfConfidenceLevel);
            _tmpConfidenceLevel = __meshTypeConverters.toConfidenceLevel(_tmp_1);
            final int _tmpEndorsementCount;
            _tmpEndorsementCount = _cursor.getInt(_cursorIndexOfEndorsementCount);
            final boolean _tmpResponderVerified;
            final int _tmp_2;
            _tmp_2 = _cursor.getInt(_cursorIndexOfResponderVerified);
            _tmpResponderVerified = _tmp_2 != 0;
            final double _tmpPriorityScore;
            _tmpPriorityScore = _cursor.getDouble(_cursorIndexOfPriorityScore);
            final String _tmpHopPath;
            _tmpHopPath = _cursor.getString(_cursorIndexOfHopPath);
            final long _tmpReceivedAt;
            _tmpReceivedAt = _cursor.getLong(_cursorIndexOfReceivedAt);
            final String _tmpLastReceivedFromPeerId;
            if (_cursor.isNull(_cursorIndexOfLastReceivedFromPeerId)) {
              _tmpLastReceivedFromPeerId = null;
            } else {
              _tmpLastReceivedFromPeerId = _cursor.getString(_cursorIndexOfLastReceivedFromPeerId);
            }
            final long _tmpExpiresAt;
            _tmpExpiresAt = _cursor.getLong(_cursorIndexOfExpiresAt);
            _item = new MessageEntity(_tmpId,_tmpType,_tmpPayloadJson,_tmpLat,_tmpLon,_tmpCreatedAt,_tmpTtl,_tmpHopCount,_tmpSenderPubKey,_tmpSignature,_tmpConfidenceLevel,_tmpEndorsementCount,_tmpResponderVerified,_tmpPriorityScore,_tmpHopPath,_tmpReceivedAt,_tmpLastReceivedFromPeerId,_tmpExpiresAt);
            _result.add(_item);
          }
          return _result;
        } finally {
          _cursor.close();
          _statement.release();
        }
      }
    }, $completion);
  }

  @Override
  public Object countMessages(final Continuation<? super Integer> $completion) {
    final String _sql = "SELECT COUNT(*) FROM messages";
    final RoomSQLiteQuery _statement = RoomSQLiteQuery.acquire(_sql, 0);
    final CancellationSignal _cancellationSignal = DBUtil.createCancellationSignal();
    return CoroutinesRoom.execute(__db, false, _cancellationSignal, new Callable<Integer>() {
      @Override
      @NonNull
      public Integer call() throws Exception {
        final Cursor _cursor = DBUtil.query(__db, _statement, false, null);
        try {
          final Integer _result;
          if (_cursor.moveToFirst()) {
            final int _tmp;
            _tmp = _cursor.getInt(0);
            _result = _tmp;
          } else {
            _result = 0;
          }
          return _result;
        } finally {
          _cursor.close();
          _statement.release();
        }
      }
    }, $completion);
  }

  @Override
  public Object getEndorsementsForMessage(final String messageId,
      final Continuation<? super List<EndorsementEntity>> $completion) {
    final String _sql = "SELECT * FROM endorsements WHERE messageId = ?";
    final RoomSQLiteQuery _statement = RoomSQLiteQuery.acquire(_sql, 1);
    int _argIndex = 1;
    _statement.bindString(_argIndex, messageId);
    final CancellationSignal _cancellationSignal = DBUtil.createCancellationSignal();
    return CoroutinesRoom.execute(__db, false, _cancellationSignal, new Callable<List<EndorsementEntity>>() {
      @Override
      @NonNull
      public List<EndorsementEntity> call() throws Exception {
        final Cursor _cursor = DBUtil.query(__db, _statement, false, null);
        try {
          final int _cursorIndexOfId = CursorUtil.getColumnIndexOrThrow(_cursor, "id");
          final int _cursorIndexOfMessageId = CursorUtil.getColumnIndexOrThrow(_cursor, "messageId");
          final int _cursorIndexOfEndorserPubKey = CursorUtil.getColumnIndexOrThrow(_cursor, "endorserPubKey");
          final int _cursorIndexOfIsResponder = CursorUtil.getColumnIndexOrThrow(_cursor, "isResponder");
          final int _cursorIndexOfLat = CursorUtil.getColumnIndexOrThrow(_cursor, "lat");
          final int _cursorIndexOfLon = CursorUtil.getColumnIndexOrThrow(_cursor, "lon");
          final int _cursorIndexOfCreatedAt = CursorUtil.getColumnIndexOrThrow(_cursor, "createdAt");
          final int _cursorIndexOfSignature = CursorUtil.getColumnIndexOrThrow(_cursor, "signature");
          final List<EndorsementEntity> _result = new ArrayList<EndorsementEntity>(_cursor.getCount());
          while (_cursor.moveToNext()) {
            final EndorsementEntity _item;
            final String _tmpId;
            _tmpId = _cursor.getString(_cursorIndexOfId);
            final String _tmpMessageId;
            _tmpMessageId = _cursor.getString(_cursorIndexOfMessageId);
            final String _tmpEndorserPubKey;
            _tmpEndorserPubKey = _cursor.getString(_cursorIndexOfEndorserPubKey);
            final boolean _tmpIsResponder;
            final int _tmp;
            _tmp = _cursor.getInt(_cursorIndexOfIsResponder);
            _tmpIsResponder = _tmp != 0;
            final double _tmpLat;
            _tmpLat = _cursor.getDouble(_cursorIndexOfLat);
            final double _tmpLon;
            _tmpLon = _cursor.getDouble(_cursorIndexOfLon);
            final long _tmpCreatedAt;
            _tmpCreatedAt = _cursor.getLong(_cursorIndexOfCreatedAt);
            final String _tmpSignature;
            _tmpSignature = _cursor.getString(_cursorIndexOfSignature);
            _item = new EndorsementEntity(_tmpId,_tmpMessageId,_tmpEndorserPubKey,_tmpIsResponder,_tmpLat,_tmpLon,_tmpCreatedAt,_tmpSignature);
            _result.add(_item);
          }
          return _result;
        } finally {
          _cursor.close();
          _statement.release();
        }
      }
    }, $completion);
  }

  @Override
  public Object getEndorsementsForMessages(final List<String> messageIds,
      final Continuation<? super List<EndorsementEntity>> $completion) {
    final StringBuilder _stringBuilder = StringUtil.newStringBuilder();
    _stringBuilder.append("SELECT * FROM endorsements WHERE messageId IN (");
    final int _inputSize = messageIds.size();
    StringUtil.appendPlaceholders(_stringBuilder, _inputSize);
    _stringBuilder.append(")");
    final String _sql = _stringBuilder.toString();
    final int _argCount = 0 + _inputSize;
    final RoomSQLiteQuery _statement = RoomSQLiteQuery.acquire(_sql, _argCount);
    int _argIndex = 1;
    for (String _item : messageIds) {
      _statement.bindString(_argIndex, _item);
      _argIndex++;
    }
    final CancellationSignal _cancellationSignal = DBUtil.createCancellationSignal();
    return CoroutinesRoom.execute(__db, false, _cancellationSignal, new Callable<List<EndorsementEntity>>() {
      @Override
      @NonNull
      public List<EndorsementEntity> call() throws Exception {
        final Cursor _cursor = DBUtil.query(__db, _statement, false, null);
        try {
          final int _cursorIndexOfId = CursorUtil.getColumnIndexOrThrow(_cursor, "id");
          final int _cursorIndexOfMessageId = CursorUtil.getColumnIndexOrThrow(_cursor, "messageId");
          final int _cursorIndexOfEndorserPubKey = CursorUtil.getColumnIndexOrThrow(_cursor, "endorserPubKey");
          final int _cursorIndexOfIsResponder = CursorUtil.getColumnIndexOrThrow(_cursor, "isResponder");
          final int _cursorIndexOfLat = CursorUtil.getColumnIndexOrThrow(_cursor, "lat");
          final int _cursorIndexOfLon = CursorUtil.getColumnIndexOrThrow(_cursor, "lon");
          final int _cursorIndexOfCreatedAt = CursorUtil.getColumnIndexOrThrow(_cursor, "createdAt");
          final int _cursorIndexOfSignature = CursorUtil.getColumnIndexOrThrow(_cursor, "signature");
          final List<EndorsementEntity> _result = new ArrayList<EndorsementEntity>(_cursor.getCount());
          while (_cursor.moveToNext()) {
            final EndorsementEntity _item_1;
            final String _tmpId;
            _tmpId = _cursor.getString(_cursorIndexOfId);
            final String _tmpMessageId;
            _tmpMessageId = _cursor.getString(_cursorIndexOfMessageId);
            final String _tmpEndorserPubKey;
            _tmpEndorserPubKey = _cursor.getString(_cursorIndexOfEndorserPubKey);
            final boolean _tmpIsResponder;
            final int _tmp;
            _tmp = _cursor.getInt(_cursorIndexOfIsResponder);
            _tmpIsResponder = _tmp != 0;
            final double _tmpLat;
            _tmpLat = _cursor.getDouble(_cursorIndexOfLat);
            final double _tmpLon;
            _tmpLon = _cursor.getDouble(_cursorIndexOfLon);
            final long _tmpCreatedAt;
            _tmpCreatedAt = _cursor.getLong(_cursorIndexOfCreatedAt);
            final String _tmpSignature;
            _tmpSignature = _cursor.getString(_cursorIndexOfSignature);
            _item_1 = new EndorsementEntity(_tmpId,_tmpMessageId,_tmpEndorserPubKey,_tmpIsResponder,_tmpLat,_tmpLon,_tmpCreatedAt,_tmpSignature);
            _result.add(_item_1);
          }
          return _result;
        } finally {
          _cursor.close();
          _statement.release();
        }
      }
    }, $completion);
  }

  @Override
  public Flow<List<PeerEntity>> observePeers() {
    final String _sql = "SELECT * FROM peers ORDER BY isConnected DESC, lastSeenAt DESC";
    final RoomSQLiteQuery _statement = RoomSQLiteQuery.acquire(_sql, 0);
    return CoroutinesRoom.createFlow(__db, false, new String[] {"peers"}, new Callable<List<PeerEntity>>() {
      @Override
      @NonNull
      public List<PeerEntity> call() throws Exception {
        final Cursor _cursor = DBUtil.query(__db, _statement, false, null);
        try {
          final int _cursorIndexOfEndpointId = CursorUtil.getColumnIndexOrThrow(_cursor, "endpointId");
          final int _cursorIndexOfPubKey = CursorUtil.getColumnIndexOrThrow(_cursor, "pubKey");
          final int _cursorIndexOfDisplayName = CursorUtil.getColumnIndexOrThrow(_cursor, "displayName");
          final int _cursorIndexOfLastSeenAt = CursorUtil.getColumnIndexOrThrow(_cursor, "lastSeenAt");
          final int _cursorIndexOfLinkQuality = CursorUtil.getColumnIndexOrThrow(_cursor, "linkQuality");
          final int _cursorIndexOfIsConnected = CursorUtil.getColumnIndexOrThrow(_cursor, "isConnected");
          final List<PeerEntity> _result = new ArrayList<PeerEntity>(_cursor.getCount());
          while (_cursor.moveToNext()) {
            final PeerEntity _item;
            final String _tmpEndpointId;
            _tmpEndpointId = _cursor.getString(_cursorIndexOfEndpointId);
            final String _tmpPubKey;
            _tmpPubKey = _cursor.getString(_cursorIndexOfPubKey);
            final String _tmpDisplayName;
            _tmpDisplayName = _cursor.getString(_cursorIndexOfDisplayName);
            final long _tmpLastSeenAt;
            _tmpLastSeenAt = _cursor.getLong(_cursorIndexOfLastSeenAt);
            final int _tmpLinkQuality;
            _tmpLinkQuality = _cursor.getInt(_cursorIndexOfLinkQuality);
            final boolean _tmpIsConnected;
            final int _tmp;
            _tmp = _cursor.getInt(_cursorIndexOfIsConnected);
            _tmpIsConnected = _tmp != 0;
            _item = new PeerEntity(_tmpEndpointId,_tmpPubKey,_tmpDisplayName,_tmpLastSeenAt,_tmpLinkQuality,_tmpIsConnected);
            _result.add(_item);
          }
          return _result;
        } finally {
          _cursor.close();
        }
      }

      @Override
      protected void finalize() {
        _statement.release();
      }
    });
  }

  @Override
  public Object getPeerStats(final String pubKey,
      final Continuation<? super PeerStatsEntity> $completion) {
    final String _sql = "SELECT * FROM peer_stats WHERE pubKey = ? LIMIT 1";
    final RoomSQLiteQuery _statement = RoomSQLiteQuery.acquire(_sql, 1);
    int _argIndex = 1;
    _statement.bindString(_argIndex, pubKey);
    final CancellationSignal _cancellationSignal = DBUtil.createCancellationSignal();
    return CoroutinesRoom.execute(__db, false, _cancellationSignal, new Callable<PeerStatsEntity>() {
      @Override
      @Nullable
      public PeerStatsEntity call() throws Exception {
        final Cursor _cursor = DBUtil.query(__db, _statement, false, null);
        try {
          final int _cursorIndexOfPubKey = CursorUtil.getColumnIndexOrThrow(_cursor, "pubKey");
          final int _cursorIndexOfTotalMessages = CursorUtil.getColumnIndexOrThrow(_cursor, "totalMessages");
          final int _cursorIndexOfInvalidSignatureCount = CursorUtil.getColumnIndexOrThrow(_cursor, "invalidSignatureCount");
          final int _cursorIndexOfMutedUntilMs = CursorUtil.getColumnIndexOrThrow(_cursor, "mutedUntilMs");
          final int _cursorIndexOfReputationScore = CursorUtil.getColumnIndexOrThrow(_cursor, "reputationScore");
          final int _cursorIndexOfLastSeenAt = CursorUtil.getColumnIndexOrThrow(_cursor, "lastSeenAt");
          final PeerStatsEntity _result;
          if (_cursor.moveToFirst()) {
            final String _tmpPubKey;
            _tmpPubKey = _cursor.getString(_cursorIndexOfPubKey);
            final int _tmpTotalMessages;
            _tmpTotalMessages = _cursor.getInt(_cursorIndexOfTotalMessages);
            final int _tmpInvalidSignatureCount;
            _tmpInvalidSignatureCount = _cursor.getInt(_cursorIndexOfInvalidSignatureCount);
            final long _tmpMutedUntilMs;
            _tmpMutedUntilMs = _cursor.getLong(_cursorIndexOfMutedUntilMs);
            final double _tmpReputationScore;
            _tmpReputationScore = _cursor.getDouble(_cursorIndexOfReputationScore);
            final long _tmpLastSeenAt;
            _tmpLastSeenAt = _cursor.getLong(_cursorIndexOfLastSeenAt);
            _result = new PeerStatsEntity(_tmpPubKey,_tmpTotalMessages,_tmpInvalidSignatureCount,_tmpMutedUntilMs,_tmpReputationScore,_tmpLastSeenAt);
          } else {
            _result = null;
          }
          return _result;
        } finally {
          _cursor.close();
          _statement.release();
        }
      }
    }, $completion);
  }

  @Override
  public Object deleteMessagesByIds(final List<String> ids,
      final Continuation<? super Integer> $completion) {
    return CoroutinesRoom.execute(__db, true, new Callable<Integer>() {
      @Override
      @NonNull
      public Integer call() throws Exception {
        final StringBuilder _stringBuilder = StringUtil.newStringBuilder();
        _stringBuilder.append("DELETE FROM messages WHERE id IN (");
        final int _inputSize = ids.size();
        StringUtil.appendPlaceholders(_stringBuilder, _inputSize);
        _stringBuilder.append(")");
        final String _sql = _stringBuilder.toString();
        final SupportSQLiteStatement _stmt = __db.compileStatement(_sql);
        int _argIndex = 1;
        for (String _item : ids) {
          _stmt.bindString(_argIndex, _item);
          _argIndex++;
        }
        __db.beginTransaction();
        try {
          final Integer _result = _stmt.executeUpdateDelete();
          __db.setTransactionSuccessful();
          return _result;
        } finally {
          __db.endTransaction();
        }
      }
    }, $completion);
  }

  @NonNull
  public static List<Class<?>> getRequiredConverters() {
    return Collections.emptyList();
  }
}
