import 'dart:typed_data';

class TrackedApp {
  final String packageName;
  final String appName;
  final bool isSocialCandidate;
  final bool reelsSupported;
  final bool isExperimental;
  bool isSelected;
  final Uint8List? iconBytes;

  TrackedApp({
    required this.packageName,
    required this.appName,
    required this.isSocialCandidate,
    required this.reelsSupported,
    required this.isExperimental,
    this.isSelected = true,
    this.iconBytes,
  });

  Map<String, dynamic> toMap() {
    return {
      'package_name': packageName,
      'app_name': appName,
      'is_social_candidate': isSocialCandidate ? 1 : 0,
      'reels_supported': reelsSupported ? 1 : 0,
      'is_experimental': isExperimental ? 1 : 0,
      'is_selected': isSelected ? 1 : 0,
    };
  }

  factory TrackedApp.fromMap(Map<String, dynamic> map, {Uint8List? icon}) {
    return TrackedApp(
      packageName: map['package_name'] as String,
      appName: map['app_name'] as String,
      isSocialCandidate: (map['is_social_candidate'] as int? ?? 1) == 1,
      reelsSupported: (map['reels_supported'] as int? ?? 0) == 1,
      isExperimental: (map['is_experimental'] as int? ?? 0) == 1,
      isSelected: (map['is_selected'] as int? ?? 1) == 1,
      iconBytes: icon,
    );
  }
}

