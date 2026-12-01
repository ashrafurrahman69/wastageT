class VideoCountEvent {
  final String id;
  final String packageName;
  final String feedType;
  final int eventTimestamp;
  final String localDateKey;
  final String detectionMethod;
  final String confidenceCategory; // "CONFIRMED", "PROBABLE", "EXPERIMENTAL"
  final String deduplicationKey;

  VideoCountEvent({
    required this.id,
    required this.packageName,
    required this.feedType,
    required this.eventTimestamp,
    required this.localDateKey,
    required this.detectionMethod,
    required this.confidenceCategory,
    required this.deduplicationKey,
  });

  Map<String, dynamic> toMap() {
    return {
      'id': id,
      'package_name': packageName,
      'feed_type': feedType,
      'event_timestamp': eventTimestamp,
      'local_date_key': localDateKey,
      'detection_method': detectionMethod,
      'confidence_category': confidenceCategory,
      'deduplication_key': deduplicationKey,
    };
  }

  factory VideoCountEvent.fromMap(Map<String, dynamic> map) {
    return VideoCountEvent(
      id: map['id'] as String,
      packageName: map['package_name'] as String,
      feedType: map['feed_type'] as String,
      eventTimestamp: map['event_timestamp'] as int,
      localDateKey: map['local_date_key'] as String,
      detectionMethod: map['detection_method'] as String,
      confidenceCategory: map['confidence_category'] as String,
      deduplicationKey: map['deduplication_key'] as String,
    );
  }

  DateTime get timestamp => DateTime.fromMillisecondsSinceEpoch(eventTimestamp);
}

