import 'package:flutter/material.dart';
import '../../core/localization/app_strings.dart';
import '../../core/models/tracked_app.dart';
import '../../core/theme/app_theme.dart';

class AppSelectionScreen extends StatefulWidget {
  final List<TrackedApp> apps;
  final VoidCallback onContinue;
  final Function(String, bool) onToggle;
  final Function(bool) onSelectAll;

  const AppSelectionScreen({
    super.key,
    required this.apps,
    required this.onContinue,
    required this.onToggle,
    required this.onSelectAll,
  });

  @override
  State<AppSelectionScreen> createState() => _AppSelectionScreenState();
}

class _AppSelectionScreenState extends State<AppSelectionScreen> {
  final TextEditingController _searchController = TextEditingController();
  String _searchQuery = '';

  @override
  void dispose() {
    _searchController.dispose();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) {
    final isDark = Theme.of(context).brightness == Brightness.dark;

    final filteredApps = widget.apps.where((app) {
      if (_searchQuery.isEmpty) return true;
      return app.appName.toLowerCase().contains(_searchQuery.toLowerCase()) ||
          app.packageName.toLowerCase().contains(_searchQuery.toLowerCase());
    }).toList();

    final selectedCount = widget.apps.where((a) => a.isSelected).length;

    return Padding(
      padding: const EdgeInsets.symmetric(horizontal: 20.0, vertical: 12.0),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Text(
            AppStrings.selectAppsTitle,
            style: Theme.of(context).textTheme.headlineSmall?.copyWith(
                  fontWeight: FontWeight.w800,
                  letterSpacing: -0.5,
                ),
          ),
          const SizedBox(height: 6),
          Text(
            AppStrings.selectAppsSubtitle,
            style: TextStyle(
              fontSize: 13,
              color: isDark ? AppTheme.darkTextSecondary : AppTheme.lightTextSecondary,
            ),
          ),
          const SizedBox(height: 16),

          // Search Field
          TextField(
            controller: _searchController,
            onChanged: (val) {
              setState(() {
                _searchQuery = val.trim();
              });
            },
            decoration: InputDecoration(
              hintText: AppStrings.searchApps,
              prefixIcon: const Icon(Icons.search, size: 20),
              filled: true,
              fillColor: isDark ? AppTheme.darkSurfaceCard : AppTheme.lightSurfaceCard,
              border: OutlineInputBorder(
                borderRadius: BorderRadius.circular(16),
                borderSide: BorderSide(
                  color: isDark ? AppTheme.darkBorder : AppTheme.lightBorder,
                ),
              ),
              enabledBorder: OutlineInputBorder(
                borderRadius: BorderRadius.circular(16),
                borderSide: BorderSide(
                  color: isDark ? AppTheme.darkBorder : AppTheme.lightBorder,
                ),
              ),
              contentPadding: const EdgeInsets.symmetric(vertical: 0, horizontal: 16),
            ),
          ),
          const SizedBox(height: 12),

          // Select All / Deselect All Action Bar
          Row(
            mainAxisAlignment: MainAxisAlignment.spaceBetween,
            children: [
              Text(
                '$selectedCount selected',
                style: TextStyle(
                  fontSize: 12,
                  fontWeight: FontWeight.w600,
                  color: AppTheme.primaryBlue,
                ),
              ),
              Row(
                children: [
                  TextButton(
                    onPressed: () => widget.onSelectAll(true),
                    child: Text(
                      AppStrings.selectAll,
                      style: const TextStyle(fontSize: 12, fontWeight: FontWeight.w600),
                    ),
                  ),
                  TextButton(
                    onPressed: () => widget.onSelectAll(false),
                    child: Text(
                      AppStrings.deselectAll,
                      style: TextStyle(
                        fontSize: 12,
                        color: isDark ? AppTheme.darkTextMuted : AppTheme.lightTextMuted,
                      ),
                    ),
                  ),
                ],
              ),
            ],
          ),

          // Apps List
          Expanded(
            child: filteredApps.isEmpty
                ? Center(
                    child: Text(
                      "No applications found",
                      style: TextStyle(
                        color: isDark ? AppTheme.darkTextMuted : AppTheme.lightTextMuted,
                      ),
                    ),
                  )
                : ListView.separated(
                    itemCount: filteredApps.length,
                    separatorBuilder: (_, index) => const SizedBox(height: 8),
                    itemBuilder: (context, index) {
                      final app = filteredApps[index];
                      return Container(
                        decoration: BoxDecoration(
                          color: isDark ? AppTheme.darkSurfaceCard : AppTheme.lightSurfaceCard,
                          borderRadius: BorderRadius.circular(16),
                          border: Border.all(
                            color: app.isSelected
                                ? AppTheme.primaryBlue.withAlpha(120)
                                : (isDark ? AppTheme.darkBorder : AppTheme.lightBorder),
                          ),
                        ),
                        child: CheckboxListTile(
                          value: app.isSelected,
                          onChanged: (val) {
                            widget.onToggle(app.packageName, val ?? false);
                          },
                          secondary: ClipRRect(
                            borderRadius: BorderRadius.circular(12),
                            child: app.iconBytes != null
                                ? Image.memory(
                                    app.iconBytes!,
                                    width: 42,
                                    height: 42,
                                    fit: BoxFit.cover,
                                  )
                                : Container(
                                    width: 42,
                                    height: 42,
                                    color: AppTheme.primaryBlue.withAlpha(40),
                                    child: Center(
                                      child: Text(
                                        app.appName.isNotEmpty ? app.appName[0].toUpperCase() : '?',
                                        style: const TextStyle(
                                          fontWeight: FontWeight.w700,
                                          color: AppTheme.primaryBlue,
                                        ),
                                      ),
                                    ),
                                  ),
                          ),
                          title: Text(
                            app.appName,
                            style: const TextStyle(
                              fontWeight: FontWeight.w600,
                              fontSize: 14,
                            ),
                          ),
                          subtitle: Row(
                            children: [
                              if (app.reelsSupported) ...[
                                Container(
                                  padding: const EdgeInsets.symmetric(horizontal: 6, vertical: 2),
                                  decoration: BoxDecoration(
                                    color: AppTheme.reelsPink.withAlpha(35),
                                    borderRadius: BorderRadius.circular(6),
                                  ),
                                  child: Text(
                                    app.isExperimental ? "Reels (Experimental)" : "Reels Supported",
                                    style: const TextStyle(
                                      fontSize: 10,
                                      fontWeight: FontWeight.w600,
                                      color: AppTheme.reelsPink,
                                    ),
                                  ),
                                ),
                              ] else ...[
                                Text(
                                  "Time tracking only",
                                  style: TextStyle(
                                    fontSize: 11,
                                    color: isDark ? AppTheme.darkTextMuted : AppTheme.lightTextMuted,
                                  ),
                                ),
                              ],
                            ],
                          ),
                          activeColor: AppTheme.primaryBlue,
                          shape: RoundedRectangleBorder(
                            borderRadius: BorderRadius.circular(16),
                          ),
                        ),
                      );
                    },
                  ),
          ),

          const SizedBox(height: 12),
          // Continue Button
          SizedBox(
            width: double.infinity,
            height: 52,
            child: ElevatedButton(
              onPressed: widget.onContinue,
              style: ElevatedButton.styleFrom(
                backgroundColor: AppTheme.primaryBlue,
                foregroundColor: Colors.white,
                elevation: 0,
                shape: RoundedRectangleBorder(
                  borderRadius: BorderRadius.circular(16),
                ),
              ),
              child: Text(
                AppStrings.continueBtn,
                style: const TextStyle(fontSize: 16, fontWeight: FontWeight.w700),
              ),
            ),
          ),
        ],
      ),
    );
  }
}
