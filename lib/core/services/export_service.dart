import 'dart:io';
import 'package:intl/intl.dart';
import 'package:path_provider/path_provider.dart';
import 'package:share_plus/share_plus.dart';
import '../database/database_helper.dart';

class ExportService {
  static final ExportService instance = ExportService._internal();
  ExportService._internal();

  final DatabaseHelper _db = DatabaseHelper.instance;

  Future<File> exportToJsonFile() async {
    final jsonContent = await _db.exportAllDataAsJson();
    final dir = await getApplicationDocumentsDirectory();
    final timestamp = DateFormat('yyyyMMdd_HHmmss').format(DateTime.now());
    final file = File('${dir.path}/wastaget_backup_$timestamp.json');
    await file.writeAsString(jsonContent);
    return file;
  }

  Future<File> exportToCsvFile() async {
    final csvContent = await _db.exportSessionsAsCsv();
    final dir = await getApplicationDocumentsDirectory();
    final timestamp = DateFormat('yyyyMMdd_HHmmss').format(DateTime.now());
    final file = File('${dir.path}/wastaget_sessions_$timestamp.csv');
    await file.writeAsString(csvContent);
    return file;
  }

  Future<void> shareJsonBackup() async {
    final file = await exportToJsonFile();
    await Share.shareXFiles(
      [XFile(file.path)],
      subject: 'WastageT Screen Time & Reels Backup (JSON)',
    );
  }

  Future<void> shareCsvSessions() async {
    final file = await exportToCsvFile();
    await Share.shareXFiles(
      [XFile(file.path)],
      subject: 'WastageT Sessions History (CSV)',
    );
  }
}

