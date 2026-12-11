import 'package:url_launcher/url_launcher.dart';
import 'contacts_service.dart';

class CommunicationService {
  final ContactsService _contactsService = ContactsService();

  /// Make a phone call. Can accept a name or number.
  Future<String> makeCall({String? contactName, String? phoneNumber}) async {
    String? number = phoneNumber;

    // If contact name given, look up the number
    if (contactName != null && number == null) {
      number = await _contactsService.getPhoneNumber(contactName);
      if (number == null) {
        return 'تعذّر العثور على جهة الاتصال «$contactName». ابحث في جهات الاتصال أولاً.';
      }
    }

    if (number == null || number.isEmpty) {
      return 'لم يتم تحديد رقم هاتف.';
    }

    try {
      final uri = Uri(scheme: 'tel', path: number);
      if (await canLaunchUrl(uri)) {
        await launchUrl(uri);
        return 'جارٍ الاتصال بالرقم $number${contactName != null ? ' ($contactName)' : ''}...';
      }
      return 'لا يمكن إجراء مكالمات على هذا الجهاز.';
    } catch (e) {
      return 'خطأ أثناء الاتصال: $e';
    }
  }

  /// Send an SMS. Can accept a name or number.
  Future<String> sendSms({
    String? contactName,
    String? phoneNumber,
    required String message,
  }) async {
    String? number = phoneNumber;

    if (contactName != null && number == null) {
      number = await _contactsService.getPhoneNumber(contactName);
      if (number == null) {
        return 'تعذّر العثور على جهة الاتصال «$contactName».';
      }
    }

    if (number == null || number.isEmpty) {
      return 'لم يتم تحديد رقم هاتف.';
    }

    try {
      final uri = Uri(
        scheme: 'sms',
        path: number,
        queryParameters: {'body': message},
      );
      if (await canLaunchUrl(uri)) {
        await launchUrl(uri);
        return 'جارٍ فتح رسالة إلى $number${contactName != null ? ' ($contactName)' : ''} بنص: «$message»';
      }
      return 'لا يمكن إرسال رسائل على هذا الجهاز.';
    } catch (e) {
      return 'خطأ أثناء إرسال الرسالة: $e';
    }
  }

  /// Send an email
  Future<String> sendEmail({
    required String to,
    String? subject,
    String? body,
  }) async {
    try {
      final uri = Uri(
        scheme: 'mailto',
        path: to,
        queryParameters: {
          if (subject != null) 'subject': subject,
          if (body != null) 'body': body,
        },
      );
      if (await canLaunchUrl(uri)) {
        await launchUrl(uri);
        return 'جارٍ فتح بريد إلى $to';
      }
      return 'لا يمكن إرسال بريد على هذا الجهاز.';
    } catch (e) {
      return 'خطأ أثناء إرسال البريد: $e';
    }
  }
}
