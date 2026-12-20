class AppUser {
  final int id;
  final String username;
  final String email;
  final String fullName;
  final String role; // ADMIN | TEACHER | STUDENT
  final String status;
  final int? defaultGradeId;

  AppUser({
    required this.id,
    required this.username,
    required this.email,
    required this.fullName,
    required this.role,
    required this.status,
    this.defaultGradeId,
  });

  factory AppUser.fromJson(Map<String, dynamic> j) => AppUser(
        id: (j['id'] as num).toInt(),
        username: j['username']?.toString() ?? '',
        email: j['email']?.toString() ?? '',
        fullName: j['fullName']?.toString() ?? '',
        role: j['role']?.toString() ?? 'STUDENT',
        status: j['status']?.toString() ?? 'ACTIVE',
        defaultGradeId: (j['defaultGradeId'] as num?)?.toInt(),
      );

  Map<String, dynamic> toJson() => {
        'id': id,
        'username': username,
        'email': email,
        'fullName': fullName,
        'role': role,
        'status': status,
        'defaultGradeId': defaultGradeId,
      };

  bool get isAdmin => role == 'ADMIN';
  bool get isTeacher => role == 'TEACHER';
  bool get isStudent => role == 'STUDENT';
  bool get isGrade1 => defaultGradeId == 1;
}

class GradeView {
  final int id;
  final int levelNumber;
  final String name;
  final String educationStage;
  final bool active;
  final List<GradeSubjectView> subjects;

  GradeView({
    required this.id,
    required this.levelNumber,
    required this.name,
    required this.educationStage,
    required this.active,
    required this.subjects,
  });

  factory GradeView.fromJson(Map<String, dynamic> j) => GradeView(
        id: (j['id'] as num).toInt(),
        levelNumber: (j['levelNumber'] as num).toInt(),
        name: j['name']?.toString() ?? '',
        educationStage: j['educationStage']?.toString() ?? '',
        active: j['active'] == true,
        subjects: ((j['subjects'] as List?) ?? [])
            .map((e) => GradeSubjectView.fromJson(e as Map<String, dynamic>))
            .toList(),
      );
}

class GradeSubjectView {
  final int gradeSubjectId;
  final int subjectId;
  final String subjectCode;
  final String subjectName;
  final bool active;

  GradeSubjectView({
    required this.gradeSubjectId,
    required this.subjectId,
    required this.subjectCode,
    required this.subjectName,
    required this.active,
  });

  factory GradeSubjectView.fromJson(Map<String, dynamic> j) => GradeSubjectView(
        gradeSubjectId: (j['gradeSubjectId'] as num).toInt(),
        subjectId: (j['subjectId'] as num).toInt(),
        subjectCode: j['subjectCode']?.toString() ?? '',
        subjectName: j['subjectName']?.toString() ?? '',
        active: j['active'] == true,
      );
}
